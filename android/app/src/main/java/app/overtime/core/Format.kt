package app.overtime.core

import java.util.Calendar
import java.util.TimeZone

/** "1h 36m", "45m", "2h". Same rounding as the design prototype. */
fun fmtMin(minutes: Int): String {
    val m = minutes.coerceAtLeast(0)
    val h = m / 60
    val r = m % 60
    return if (h > 0) (if (r > 0) "${h}h ${r}m" else "${h}h") else "${r}m"
}

fun signedMin(n: Int): String = (if (n > 0) "+" else if (n < 0) "-" else "") + fmtMin(kotlin.math.abs(n))

/** The "day" runs 06:00 to 06:00 local time; limits reset at the boundary. */
object Day {
    const val RESET_HOUR = 6

    fun start(now: Long = System.currentTimeMillis(), tz: TimeZone = TimeZone.getDefault()): Long {
        val c = Calendar.getInstance(tz).apply { timeInMillis = now }
        c.set(Calendar.HOUR_OF_DAY, RESET_HOUR); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis > now) c.add(Calendar.DAY_OF_YEAR, -1)
        return c.timeInMillis
    }

    fun next(now: Long = System.currentTimeMillis(), tz: TimeZone = TimeZone.getDefault()): Long {
        val c = Calendar.getInstance(tz).apply { timeInMillis = start(now, tz) }
        c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** yyyy-MM-dd of the day's start, matches the server's day key. */
    fun key(now: Long = System.currentTimeMillis(), tz: TimeZone = TimeZone.getDefault()): String {
        val c = Calendar.getInstance(tz).apply { timeInMillis = start(now, tz) }
        return "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun tzOffsetMinutes(now: Long = System.currentTimeMillis()): Int = TimeZone.getDefault().getOffset(now) / 60000

    /** "Opens in 8h 19m" */
    fun untilReset(now: Long = System.currentTimeMillis()): String {
        val mins = ((next(now) - now) / 60000).toInt()
        return "${mins / 60}h ${mins % 60}m"
    }
}
