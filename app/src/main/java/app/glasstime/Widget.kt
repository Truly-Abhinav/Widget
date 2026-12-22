package app.glasstime

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        rv.setInt(
            R.id.delta, "setBackgroundResource",
            when (d?.second) { -1 -> R.drawable.pill_good; 1 -> R.drawable.pill_warn; else -> R.drawable.pill_bg },
        )
        rv.setTextColor(
            R.id.delta,
            when (d?.second) { -1 -> 0xFF1E9E4A.toInt(); 1 -> 0xFFC2670A.toInt(); else -> 0xFF5B5F66.toInt() },
        )
        rv.setImageViewBitmap(R.id.hdr_icon, GlassChart.headerIcon(((15 * ctx.resources.displayMetrics.density).toInt() * 2).coerceAtLeast(40)))

        val dens = ctx.resources.displayMetrics.density
        val chartW = ((wDp - 28) * dens).toInt().coerceAtLeast(200)
        val chartH = ((hDp - 28 - 47 - 50 - 12).coerceAtLeast(34) * dens).toInt()
        val hour = java.time.LocalTime.now().hour
        rv.setImageViewBitmap(R.id.chart, GlassChart.render(s.hours, hour, chartW, chartH, dens))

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
        val bmp = GlassChart.tonedIcon(ctx, row.pkg, 96)
        if (bmp != null) rv.setImageViewBitmap(iconId, bmp) else rv.setImageViewResource(iconId, R.drawable.icon_placeholder)
        rv.setTextViewText(nameId, row.label)
        rv.setTextViewText(detailId, detail(row))
    }
}
