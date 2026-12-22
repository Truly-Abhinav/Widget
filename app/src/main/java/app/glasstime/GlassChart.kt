package app.glasstime

import android.graphics.*
import kotlin.math.max
import kotlin.math.min

/** Light "liquid glass" chart: dashed grid, glossy blue-grey capsules. Also draws the header icon. */
object GlassChart {
    fun render(hours: LongArray, currentHour: Int, w: Int, h: Int, d: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val labelH = 11f * d
        val chartH = h - labelH - 4f * d

        // 8 bars, one per 3 hours (12a-3a, 3a-6a, ... 9p-12a)
        val n = 8
        val buckets = LongArray(n) { b -> hours[b * 3] + hours[b * 3 + 1] + hours[b * 3 + 2] }
        val curB = currentHour / 3
        val slot = w / n.toFloat()
        val bw = min(slot * 0.40f, 15f * d)
        val maxV = max(buckets.maxOrNull() ?: 0L, 30 * 60_000L).toFloat()

        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 0.8f * d; color = 0x40607080
            pathEffect = DashPathEffect(floatArrayOf(4f * d, 4f * d), 0f)
        }
        for (k in 0..3) {
            val y = chartH * k / 4f + 0.5f * d
            c.drawLine(0f, y, w.toFloat(), y, grid)
        }
        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f * d; color = 0x55607080 }
        c.drawLine(0f, chartH, w.toFloat(), chartH, base)

        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40405A78; maskFilter = BlurMaskFilter(2f * d, BlurMaskFilter.Blur.NORMAL) }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.7f * d; color = 0x66FFFFFF }
        val spec = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8CFFFFFF.toInt() }

        for (i in 0 until n) {
            val v = buckets[i]
            if (v <= 0) continue
            val cx = (i + 0.5f) * slot
            val x = cx - bw / 2f
            val bh = max(bw, chartH * (v / maxV))
            val top = chartH - bh
            val r = bw / 2f
            val rect = RectF(x, top, x + bw, chartH)
            val cur = i == curB
            fill.shader = LinearGradient(
                0f, top, 0f, chartH,
                if (cur) 0xFFB4D2F4.toInt() else 0xFFB3C6D9.toInt(),
                if (cur) 0xFF5F92D2.toInt() else 0xFF7C97B3.toInt(),
                Shader.TileMode.CLAMP,
            )
            c.drawRoundRect(RectF(x, top + 1.2f * d, x + bw, chartH + 1.2f * d), r, r, shadow)
            c.drawRoundRect(rect, r, r, fill)
            c.drawRoundRect(rect, r, r, edge)
            if (bh > bw * 1.8f) {
                val sx = x + bw * 0.22f
                c.drawRoundRect(RectF(sx, top + bw * 0.5f, sx + bw * 0.16f, top + min(bh * 0.7f, bw * 4f)), bw * 0.08f, bw * 0.08f, spec)
            }
        }

        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6B7078.toInt(); textSize = 8.5f * d; textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        listOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p").forEach { (hr, t) ->
            val tw = label.measureText(t)
            val x = if (hr == 0) tw / 2f else min(max(hr / 24f * w, tw / 2f), w - tw / 2f)
            c.drawText(t, x, h - 1f * d, label)
        }
        return bmp
    }

    /** Small indigo hourglass app badge for the widget header. */
    fun headerIcon(px: Int): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = px.toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, s, s, 0xFF8B7CF8.toInt(), 0xFF4B3FD8.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(0f, 0f, s, s), s * 0.26f, s * 0.26f, p)
        p.shader = null; p.color = 0xF2FFFFFF.toInt()
        val cx = s / 2f; val half = s * 0.19f
        val top = s * 0.26f; val mid = s * 0.5f; val bot = s * 0.74f
        val path = Path().apply {
            moveTo(cx - half, top); lineTo(cx + half, top); lineTo(cx, mid); close()
            moveTo(cx, mid); lineTo(cx + half, bot); lineTo(cx - half, bot); close()
        }
        c.drawPath(path, p)
        c.drawRoundRect(RectF(cx - half - s * 0.04f, top - s * 0.06f, cx + half + s * 0.04f, top), s * 0.03f, s * 0.03f, p)
        c.drawRoundRect(RectF(cx - half - s * 0.04f, bot, cx + half + s * 0.04f, bot + s * 0.06f), s * 0.03f, s * 0.03f, p)
        return bmp
    }
}
