package app.glasstime

import android.content.Context
import android.graphics.*
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.abs

data class AppRow(val pkg: String, val label: String, val fgMs: Long, val launches: Int)

class Summary(
    val todayMs: Long,
    val hours: LongArray,
    val yesterdaySameMs: Long?,
    val mostUsed: AppRow?,
    val mostOpened: AppRow?,
)

object Fmt {
    fun dur(ms: Long): String {
        val m = ms / 60_000; val h = m / 60; val mm = m % 60
        return if (h > 0) "${h}h %02dm".format(mm) else "${mm}m"
    }

    fun spanned(ms: Long): CharSequence {
        val m = ms / 60_000; val h = m / 60; val mm = m % 60
        val sb = SpannableStringBuilder()
        fun part(n: String, unit: String) {
            sb.append(n)
            val s = sb.length
            sb.append(unit)
            sb.setSpan(RelativeSizeSpan(0.5f), s, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(ForegroundColorSpan(0xCC111214.toInt()), s, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (h > 0) { part("$h", "h"); sb.append(" "); part("%02d".format(mm), "m") } else part("$mm", "m")
        return sb
    }

    /** Returns (text, sign) where sign -1 = less than yesterday, 0 = same, 1 = more; null if no yesterday data. */
    fun delta(today: Long, yesterdaySame: Long?): Pair<String, Int>? {
        if (yesterdaySame == null) return null
        val d = today - yesterdaySame
        return when {
            abs(d) < 60_000 -> "Same as yesterday" to 0
            d < 0 -> "▼ ${dur(-d)} vs yesterday" to -1
            else -> "▲ ${dur(d)} vs yesterday" to 1
        }
    }

    fun opens(n: Int) = if (n == 1) "1 open" else "$n opens"
}

object Apps {
    fun launchable(ctx: Context, pkg: String) = ctx.packageManager.getLaunchIntentForPackage(pkg) != null

    fun label(ctx: Context, pkg: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /** Native app icon, clipped to a rounded square. */
    fun icon(ctx: Context, pkg: String, px: Int): Bitmap? = runCatching {
        val src = ctx.packageManager.getApplicationIcon(pkg).toBitmap(px, px, Bitmap.Config.ARGB_8888)
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawRoundRect(0f, 0f, px.toFloat(), px.toFloat(), px * 0.24f, px * 0.24f, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        c.drawBitmap(src, 0f, 0f, p)
        out
    }.getOrNull()
}

object UsageRepository {
    private val lock = Mutex()

    /** Recomputes today and yesterday from UsageEvents (first run: back-fills what Android still retains). */
    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        if (!UsageCollector.hasPermission(ctx)) return@withContext
        lock.withLock {
            val dao = AppDb.get(ctx).dao()
            val now = System.currentTimeMillis()
            val today = LocalDate.now()
            val back = if (dao.firstDay() == null) 30 else 1
            for (i in back downTo 1) store(ctx, dao, today.minusDays(i.toLong()), now, force = false)
            store(ctx, dao, today, now, force = true)
        }
    }

    private suspend fun store(ctx: Context, dao: UsageDao, day: LocalDate, now: Long, force: Boolean) {
        val r = UsageCollector.collect(ctx, day, now)
        if (!r.hadEvents && !force) return // never overwrite stored history with an empty read
        val d = day.toEpochDay()
        dao.replaceDay(
            d,
            r.apps.filter { it.value.ms > 0 || it.value.launches > 0 }
                .map { AppDaily(d, it.key, it.value.ms, it.value.launches) },
            r.hours.mapIndexed { h, ms -> HourDaily(d, h, ms) },
        )
    }

    suspend fun summary(ctx: Context): Summary = withContext(Dispatchers.IO) {
        val dao = AppDb.get(ctx).dao()
        val td = LocalDate.now().toEpochDay()
        val today = LongArray(24); val yest = LongArray(24); var yHas = false
        dao.hours(td - 1, td).forEach { if (it.day == td) today[it.hour] = it.ms else { yest[it.hour] = it.ms; yHas = true } }
        val now = ZonedDateTime.now()
        val frac = (now.minute * 60 + now.second) / 3600.0
        val same = yest.take(now.hour).sum() + (yest[now.hour] * frac).toLong()
        val rows = dao.apps(td, td).filter { Apps.launchable(ctx, it.pkg) }
            .map { AppRow(it.pkg, Apps.label(ctx, it.pkg), it.fgMs, it.launches) }
        Summary(
            todayMs = today.sum(),
            hours = today,
            yesterdaySameMs = if (yHas) same else null,
            mostUsed = rows.maxByOrNull { it.fgMs }?.takeIf { it.fgMs > 0 },
            mostOpened = rows.maxByOrNull { it.launches }?.takeIf { it.launches > 0 },
        )
    }
}
