package app.glasstime

import android.graphics.*
import kotlin.math.max
import kotlin.math.min

/** Vivid hourly chart: glass capsule tracks, glowing gradient bars with a specular highlight. */
object GlassChart {
    fun render(hours: LongArray, currentHour: Int, w: Int, h: Int, d: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val labelH = 11f * d
        val chartH = h - labelH - 4f * d
        val slot = w / 24f
        val bw = slot * 0.62f
        val maxV = max(hours.maxOrNull() ?: 0L, 20 * 60_000L).toFloat()

        val track = Paint(Paint.ANTI_ALIAS_FLAG)
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.6f * d; color = 0x2EFFFFFF }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(3.5f * d, BlurMaskFilter.Blur.NORMAL) }
        val spec = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x73FFFFFF }

        for (i in 0..23) {
            val x = i * slot + (slot - bw) / 2f
            val r = bw / 2f
            track.color = if (i > currentHour) 0x14FFFFFF else 0x24FFFFFF
            val tr = RectF(x, 0f, x + bw, chartH)
            c.drawRoundRect(tr, r, r, track)
            c.drawRoundRect(tr, r, r, rim)

            val v = hours[i]
            if (v <= 0) continue
            val bh = max(bw * 1.4f, chartH * (v / maxV))
            val top = chartH - bh
            val cur = i == currentHour
            val colors = if (cur)
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFC4D6FF.toInt(), 0xFF9DB4FF.toInt())
            else
                intArrayOf(0xFF5EEBFF.toInt(), 0xFF6C8CFF.toInt(), 0xFFB066FF.toInt())
            val shader = LinearGradient(0f, top, 0f, chartH, colors, floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            val rect = RectF(x, top, x + bw, chartH)

            glow.shader = shader; glow.alpha = 170
            c.drawRoundRect(rect, r, r, glow)
            fill.shader = shader
            c.drawRoundRect(rect, r, r, fill)
            if (bh > bw * 2f) {
                val sx = x + bw * 0.2f
                c.drawRoundRect(RectF(sx, top + bw * 0.45f, sx + bw * 0.16f, top + min(bh * 0.55f, bw * 2.6f)), bw * 0.08f, bw * 0.08f, spec)
            }
        }

        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xBFFFFFFF.toInt(); textSize = 8.5f * d; textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        listOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p").forEach { (hr, t) ->
            val tw = label.measureText(t)
            val x = min(max((hr + 0.5f) * slot, tw / 2f), w - tw / 2f)
            c.drawText(t, x, h - 1f * d, label)
        }
        return bmp
    }
}
