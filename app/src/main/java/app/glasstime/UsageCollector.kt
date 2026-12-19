package app.glasstime

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Pure helper (unit-tested): adds the interval [a, b) in epoch ms to 24 hour buckets in the given zone. */
fun splitIntoHours(a: Long, b: Long, zone: ZoneId, hours: LongArray) {
    var cur = a
    while (cur < b) {
        val z = Instant.ofEpochMilli(cur).atZone(zone)
        val next = z.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
        val seg = minOf(b, next)
        hours[z.hour] += seg - cur
        cur = seg
    }
}

object UsageCollector {
    class Agg { var ms = 0L; var launches = 0 }
    class DayResult(val apps: Map<String, Agg>, val hours: LongArray, val hadEvents: Boolean)

    fun hasPermission(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT)
            ctx.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        else mode == AppOpsManager.MODE_ALLOWED
    }

    /** Launchers and system UI are not "screen time" of an app. */
    @Suppress("DEPRECATION")
    private fun excluded(ctx: Context): Set<String> {
        val s = mutableSetOf("com.android.systemui", "android")
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        ctx.packageManager.queryIntentActivities(home, 0).forEach { s += it.activityInfo.packageName }
        return s
    }

    fun collect(ctx: Context, day: LocalDate, now: Long): DayResult {
        val zone = ZoneId.systemDefault()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = minOf(day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), now)
        val apps = HashMap<String, Agg>()
        val hours = LongArray(24)
        if (end <= start) return DayResult(apps, hours, false)

        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        // Look back a few hours so an app already in the foreground at midnight is not missed.
        val events = usm.queryEvents(start - 6 * 3_600_000L, end) ?: return DayResult(apps, hours, false)
        val skip = excluded(ctx)
        val open = HashMap<String, Long>()
        var last: String? = null
        var any = false

        fun add(pkg: String, a0: Long, b0: Long) {
            val a = maxOf(a0, start); val b = minOf(b0, end)
            if (b <= a) return
            apps.getOrPut(pkg) { Agg() }.ms += b - a
            splitIntoHours(a, b, zone, hours)
        }
        fun close(pkg: String, t: Long) { val s = open.remove(pkg) ?: return; add(pkg, s, t) }
        fun closeAll(t: Long) { open.keys.toList().forEach { close(it, t) } }

        val ev = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val t = ev.timeStamp
            val pkg = ev.packageName ?: continue
            when (ev.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (t >= start) any = true
                    if (pkg in skip) { closeAll(t); last = pkg }
                    else {
                        if (pkg !in open) {
                            open[pkg] = t
                            // A launch = coming to this app from another app, the launcher, or a locked screen.
                            if (t >= start && pkg != last) apps.getOrPut(pkg) { Agg() }.launches++
                        }
                        last = pkg
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> { if (t >= start) any = true; close(pkg, t) }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    if (t >= start) any = true
                    closeAll(t); last = null
                }
            }
        }
        closeAll(end)
        return DayResult(apps, hours, any)
    }
}
