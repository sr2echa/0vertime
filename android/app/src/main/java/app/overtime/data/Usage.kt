package app.overtime.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import app.overtime.core.Day

fun hasUsageAccess(ctx: Context): Boolean {
    val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    @Suppress("DEPRECATION")
    return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
}

class Snapshot(val seconds: Map<String, Int>, val foreground: String?)

/** Folds UsageEvents into closed seconds per package, with sessions that may still be open. */
private class Scan {
    val closedMs = HashMap<String, Long>()
    val resumed = HashMap<String, MutableSet<String>>() // pkg -> resumed activity classes
    val openSince = HashMap<String, Long>()
    var lastResumedPkg: String? = null

    fun consume(ev: UsageEvents) {
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            val pkg = e.packageName ?: continue
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    val set = resumed.getOrPut(pkg) { mutableSetOf() }
                    if (set.isEmpty()) openSince[pkg] = e.timeStamp
                    set.add(e.className ?: "")
                    lastResumedPkg = pkg
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val set = resumed[pkg] ?: continue
                    set.remove(e.className ?: "")
                    if (set.isEmpty()) close(pkg, e.timeStamp)
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN -> {
                    for (p in openSince.keys.toList()) { resumed[p]?.clear(); close(p, e.timeStamp) }
                }
            }
        }
    }

    private fun close(pkg: String, t: Long) {
        val since = openSince.remove(pkg) ?: return
        closedMs[pkg] = (closedMs[pkg] ?: 0) + (t - since).coerceAtLeast(0)
    }

    fun snapshot(now: Long): Snapshot {
        val out = HashMap<String, Int>()
        for ((p, ms) in closedMs) out[p] = (ms / 1000).toInt()
        for ((p, since) in openSince) out[p] = (((closedMs[p] ?: 0) + (now - since)) / 1000).toInt()
        val fg = resumed.entries.firstOrNull { it.key == lastResumedPkg && it.value.isNotEmpty() }?.key
            ?: resumed.entries.firstOrNull { it.value.isNotEmpty() }?.key
        return Snapshot(out, fg)
    }
}

/** Foreground time per package since the current 06:00. Incremental: only new events are read on each refresh. */
class UsageReader(private val ctx: Context) {
    private val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private var dayStart = 0L
    private var lastEnd = 0L
    private var scan = Scan()

    @Synchronized
    fun refresh(now: Long = System.currentTimeMillis()): Snapshot {
        val start = Day.start(now)
        if (start != dayStart) { dayStart = start; lastEnd = start; scan = Scan() }
        scan.consume(usm.queryEvents(lastEnd, now))
        lastEnd = now
        return scan.snapshot(now)
    }

    /** One-off scan of any window, used to close a finished day. */
    fun secondsBetween(from: Long, to: Long): Map<String, Int> =
        Scan().also { it.consume(usm.queryEvents(from, to)) }.snapshot(to).seconds

    class History(val week: IntArray, val hours: IntArray, val opens: Int, val longestMin: Int)

    /** Last 7 06:00-days (oldest first, last = today), two-hour buckets, opens today, longest session. */
    fun history(pkg: String, now: Long = System.currentTimeMillis()): History {
        val today = Day.start(now)
        val from = today - 6 * DAY_MS
        val ev = usm.queryEvents(from, now)
        val week = IntArray(7); val hours = IntArray(12)
        val off = java.util.TimeZone.getDefault().getOffset(now)
        var opens = 0; var longest = 0L
        val e = UsageEvents.Event()
        var since = -1L; val live = mutableSetOf<String>()
        fun end(t: Long) {
            if (since < 0) return
            longest = maxOf(longest, t - since)
            var c = since
            while (c < t) { // split on day and 2h boundaries
                val dayIdx = ((c - from) / DAY_MS).toInt().coerceIn(0, 6)
                val nextHour = (c / HOUR_MS + 1) * HOUR_MS
                val seg = minOf(t, nextHour) - c
                week[dayIdx] += (seg / 1000).toInt()
                hours[(((c + off) % DAY_MS) / HOUR_MS / 2).toInt()] += (seg / 1000).toInt()
                c += seg
            }
            since = -1
        }
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            if (e.packageName != pkg) { if (e.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE) { live.clear(); end(e.timeStamp) }; continue }
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> { if (live.isEmpty()) { since = e.timeStamp; if (e.timeStamp >= today) opens++ }; live.add(e.className ?: "") }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> { live.remove(e.className ?: ""); if (live.isEmpty()) end(e.timeStamp) }
            }
        }
        if (since >= 0) end(now)
        return History(IntArray(7) { week[it] / 60 }, IntArray(12) { hours[it] / 60 }, opens, (longest / 60000).toInt())
    }

    private companion object { const val HOUR_MS = 3_600_000L; const val DAY_MS = 86_400_000L }
}
