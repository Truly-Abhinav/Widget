package app.glasstime

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

class ScreenTimeWidget : AppWidgetProvider() {
    override fun onEnabled(context: Context) = Scheduler.ensure(context)

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        Scheduler.ensure(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                UsageRepository.refresh(context)
                WidgetRenderer.updateAll(context)
            } finally { pending.finish() }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { WidgetRenderer.updateAll(context) } finally { pending.finish() }
        }
    }
}

object WidgetRenderer {
    suspend fun updateAll(ctx: Context) = withContext(Dispatchers.Default) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, ScreenTimeWidget::class.java))
        if (ids.isEmpty()) return@withContext
        val s = if (UsageCollector.hasPermission(ctx)) UsageRepository.summary(ctx) else null
        for (id in ids) {
            val o = mgr.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).coerceAtLeast(150)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180).coerceAtLeast(100)
            mgr.updateAppWidget(id, build(ctx, s, w, h))
        }
    }

    private fun build(ctx: Context, s: Summary?, wDp: Int, hDp: Int): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_screen_time)
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        rv.setOnClickPendingIntent(R.id.root, open)
        if (s == null) {
            rv.setViewVisibility(R.id.content, View.GONE)
            rv.setViewVisibility(R.id.empty, View.VISIBLE)
            return rv
        }
        rv.setViewVisibility(R.id.content, View.VISIBLE)
        rv.setViewVisibility(R.id.empty, View.GONE)
        rv.setTextViewText(R.id.total, Fmt.spanned(s.todayMs))

        val d = Fmt.delta(s.todayMs, s.yesterdaySameMs)
        rv.setTextViewText(R.id.delta, d?.first ?: "No yesterday data")
        rv.setTextColor(
            R.id.delta,
            when (d?.second) { -1 -> 0xFF6EE7A8.toInt(); 1 -> 0xFFFFB86B.toInt(); else -> 0xCCFFFFFF.toInt() },
        )

        val dens = ctx.resources.displayMetrics.density
        val chartW = ((wDp - 28) * dens).toInt().coerceAtLeast(200)
        val chartH = ((hDp - 28 - 47 - 50 - 12).coerceAtLeast(34) * dens).toInt()
        val hour = java.time.LocalTime.now().hour
        rv.setImageViewBitmap(R.id.chart, ChartRenderer.render(s.hours, hour, chartW, chartH, dens))

        tile(ctx, rv, s.mostUsed, R.id.used_icon, R.id.used_name, R.id.used_detail) { Fmt.dur(it.fgMs) }
        tile(ctx, rv, s.mostOpened, R.id.opened_icon, R.id.opened_name, R.id.opened_detail) { Fmt.opens(it.launches) }
        return rv
    }

    private fun tile(ctx: Context, rv: RemoteViews, row: AppRow?, iconId: Int, nameId: Int, detailId: Int, detail: (AppRow) -> String) {
        if (row == null) {
            rv.setImageViewResource(iconId, R.drawable.icon_placeholder)
            rv.setTextViewText(nameId, "—")
            rv.setTextViewText(detailId, "No data yet")
            return
        }
        val bmp = Apps.icon(ctx, row.pkg, 96)
        if (bmp != null) rv.setImageViewBitmap(iconId, bmp) else rv.setImageViewResource(iconId, R.drawable.icon_placeholder)
        rv.setTextViewText(nameId, row.label)
        rv.setTextViewText(detailId, detail(row))
    }
}

object ChartRenderer {
    fun render(hours: LongArray, currentHour: Int, w: Int, h: Int, d: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val labelH = 11f * d
        val chartH = h - labelH - 4f * d
        val slot = w / 24f
        val bw = slot * 0.56f
        val maxV = max(hours.maxOrNull() ?: 0L, 20 * 60_000L).toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        p.color = 0x14FFFFFF; p.strokeWidth = 0.75f * d
        c.drawLine(0f, chartH, w.toFloat(), chartH, p)

        for (i in 0..23) {
            val x = i * slot + (slot - bw) / 2f
            val v = hours[i]
            val future = i > currentHour
            val bh = if (v > 0) max(bw, chartH * (v / maxV)) else bw
            val top = chartH - bh
            if (v <= 0) {
                p.shader = null; p.color = if (future) 0x0AFFFFFF else 0x1FFFFFFF
            } else {
                val cur = i == currentHour
                p.shader = LinearGradient(
                    0f, top, 0f, chartH,
                    if (cur) 0xFFFFFFFF.toInt() else 0xFFA5D3FF.toInt(),
                    if (cur) 0xFFB9C6FF.toInt() else 0xFF7C83FF.toInt(),
                    Shader.TileMode.CLAMP,
                )
            }
            c.drawRoundRect(RectF(x, top, x + bw, chartH), bw / 2f, bw / 2f, p)
        }
        p.shader = null
        p.color = 0x73FFFFFF; p.textSize = 8f * d; p.textAlign = Paint.Align.CENTER
        listOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p").forEach { (hr, t) ->
            val tw = p.measureText(t)
            val x = min(max((hr + 0.5f) * slot, tw / 2f), w - tw / 2f)
            c.drawText(t, x, h - 1f * d, p)
        }
        return bmp
    }
}
