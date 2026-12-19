package app.glasstime

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class Range(val label: String, val days: Int) { DAY("Day", 1), WEEK("Week", 7), MONTH("Month", 30) }

data class Bar(val label: String, val ms: Long, val tracked: Boolean, val highlight: Boolean, val detail: String)

class DashData(
    val range: Range,
    val summary: Summary,
    val bars: List<Bar>,
    val axis: List<String>,
    val totalMs: Long,
    val avgMs: Long,
    val avgLabel: String,
    val launches: Int,
    val apps: List<AppRow>,
    val heat: Array<DoubleArray>,
    val heatDays: Int,
    val insights: List<String>,
)

fun hourName(h: Int): String = "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "AM" else "PM"}"

object DashboardLoader {
    suspend fun load(ctx: Context, range: Range): DashData = withContext(Dispatchers.IO) {
        UsageRepository.refresh(ctx)
        val summary = UsageRepository.summary(ctx)
        val dao = AppDb.get(ctx).dao()
        val td = LocalDate.now().toEpochDay()
        val hours = dao.hours(td - 29, td)
        val appsAll = dao.apps(td - 29, td)

        val byDay = HashMap<Long, LongArray>()
        hours.forEach { byDay.getOrPut(it.day) { LongArray(24) }[it.hour] = it.ms }
        val dayTotal: Map<Long, Long> = byDay.mapValues { it.value.sum() }
        val from = td - (range.days - 1)
        val fmt = DateTimeFormatter.ofPattern("EEE, d MMM")

        val (bars, axis) = when (range) {
            Range.DAY -> {
                val h = byDay[td] ?: LongArray(24)
                val nowH = ZonedDateTime.now().hour
                (0..23).map { Bar("", h[it], true, it == nowH, "${hourName(it)} – ${hourName((it + 1) % 24)}") } to
                    listOf("12 AM", "6 AM", "12 PM", "6 PM")
            }
            Range.WEEK -> (0..6).map { i ->
                val d = from + i; val ld = LocalDate.ofEpochDay(d)
                Bar(ld.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                    dayTotal[d] ?: 0L, byDay.containsKey(d), d == td, ld.format(fmt))
            } to emptyList()
            Range.MONTH -> (0..29).map { i ->
                val d = from + i; val ld = LocalDate.ofEpochDay(d)
                Bar("", dayTotal[d] ?: 0L, byDay.containsKey(d), d == td, ld.format(fmt))
            } to listOf(LocalDate.ofEpochDay(from).format(DateTimeFormatter.ofPattern("d MMM")),
                LocalDate.ofEpochDay(from + 15).format(DateTimeFormatter.ofPattern("d MMM")), "Today")
        }

        val inRange = (from..td).filter { byDay.containsKey(it) }
        val totalMs = inRange.sumOf { dayTotal[it] ?: 0L }
        val avgDays = if (range == Range.DAY) (td - 6..td).filter { byDay.containsKey(it) } else inRange
        val avgMs = if (avgDays.isEmpty()) 0L else avgDays.sumOf { dayTotal[it] ?: 0L } / avgDays.size
        val avgLabel = if (range == Range.DAY) "7-day average" else "Daily average"
        val rangeApps = appsAll.filter { it.day in from..td }
        val launches = rangeApps.sumOf { it.launches }

        val apps = rangeApps.groupBy { it.pkg }
            .filter { Apps.launchable(ctx, it.key) }
            .map { (pkg, rows) -> AppRow(pkg, Apps.label(ctx, pkg), rows.sumOf { it.fgMs }, rows.sumOf { it.launches }) }
            .sortedByDescending { it.fgMs }

        // Heatmap: average screen time per weekday x hour over the stored days.
        val heatSum = Array(7) { DoubleArray(24) }; val cnt = IntArray(7)
        byDay.forEach { (day, arr) ->
            val wd = LocalDate.ofEpochDay(day).dayOfWeek.value - 1
            cnt[wd]++
            for (h in 0..23) heatSum[wd][h] += arr[h].toDouble()
        }
        for (wd in 0..6) if (cnt[wd] > 0) for (h in 0..23) heatSum[wd][h] /= cnt[wd]

        // Insights: every sentence is computed from stored data and only shown when it has support.
        val ins = ArrayList<String>()
        val win = (td - 13..td).filter { byDay.containsKey(it) }
        if (win.size >= 3) {
            val perHour = LongArray(24)
            win.forEach { d -> for (h in 0..23) perHour[h] += byDay[d]!![h] }
            val all = perHour.sum()
            if (all > 0) {
                val pk = perHour.indices.maxByOrNull { perHour[it] }!!
                ins += "Your busiest hour is ${hourName(pk)} – ${hourName((pk + 1) % 24)}."
                val night = (0..4).sumOf { perHour[it] }
                if (night * 100 / all >= 8) ins += "${night * 100 / all}% of your screen time happens between 12 and 5 AM."
            }
        }
        val prior = (td - 7 until td).filter { byDay.containsKey(it) }
        if (prior.size >= 2) {
            val a = prior.sumOf { dayTotal[it] ?: 0L } / prior.size
            if (a > 0) ins += "Today you're at ${(summary.todayMs * 100 / a)}% of your usual day (${Fmt.dur(a)})."
        }
        val wdTotals = HashMap<Int, MutableList<Long>>()
        byDay.forEach { (d, _) -> wdTotals.getOrPut(LocalDate.ofEpochDay(d).dayOfWeek.value) { mutableListOf() } += (dayTotal[d] ?: 0L) }
        if (byDay.size >= 5 && wdTotals.size >= 4) {
            val best = wdTotals.maxByOrNull { it.value.average() }!!
            val name = java.time.DayOfWeek.of(best.key).getDisplayName(TextStyle.FULL, Locale.getDefault())
            ins += "${name}s are your heaviest days, averaging ${Fmt.dur(best.value.average().toLong())}."
        }
        if (totalMs > 0 && apps.isNotEmpty() && apps[0].fgMs > 0) {
            val where = when (range) { Range.DAY -> "today"; Range.WEEK -> "this week"; Range.MONTH -> "this month" }
            ins += "${apps[0].label} takes ${apps[0].fgMs * 100 / totalMs}% of your screen time $where."
        }
        if (inRange.isNotEmpty() && launches > 0) ins += "You open an app about ${launches / inRange.size} times a day."
        if (ins.isEmpty()) ins += "Insights appear once a few days of usage have been recorded."

        DashData(range, summary, bars, axis, totalMs, avgMs, avgLabel, launches, apps, heatSum, byDay.size, ins)
    }
}
