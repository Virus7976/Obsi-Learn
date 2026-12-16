package app.obsilearn.data

/**
 * Counts a full read of a file. A read counts when you reach the end after being before 90% in this sitting,
 * so opening a file you finished, still at its end, does not count again. Read it once more from the top and it does.
 * [start] is where the file opened, 0..1: a short file that opens at its start and fits on the screen counts at once.
 */
class ReadCounter(start: Double = 1.0) {
    private var early = start < 0.9

    /** Tells the counter how far in you are now, 0..1. True when this reaches the end of a read. */
    fun at(frac: Double): Boolean {
        if (frac < 0.9) early = true
        if (frac >= 0.97 && early) { early = false; return true }
        return false
    }
}

/** When you last read something, in words: "Today", "Yesterday", "3 days ago", "5 weeks ago". */
fun readWhen(ms: Long, now: Long = System.currentTimeMillis()): String {
    if (ms <= 0) return ""
    val zone = java.time.ZoneId.systemDefault()
    val days = java.time.temporal.ChronoUnit.DAYS.between(
        java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate(),
        java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate(),
    ).coerceAtLeast(0)
    return when {
        days == 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 14 -> "$days days ago"
        days < 60 -> "${days / 7} weeks ago"
        else -> "${days / 30} months ago"
    }
}

/** "Read once", "Read 3 times", or nothing. */
fun readTimes(n: Int): String = when { n <= 0 -> ""; n == 1 -> "Read once"; else -> "Read $n times" }
