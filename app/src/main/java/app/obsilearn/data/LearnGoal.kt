package app.obsilearn.data

import java.time.LocalDate

/**
 * A daily learning goal: minutes a day. Time counts the same way as Stats: watching, listening and reading
 * in ObsiLearn. Pure, so it can be tested.
 */
object LearnGoal {
    /** The goals offered, in minutes. 0 turns it off. */
    val CHOICES = listOf(10, 15, 20, 30, 45, 60, 90)

    /** How far today is, 0..1. */
    fun fraction(sec: Int, goalMin: Int): Float = if (goalMin <= 0) 0f else (sec / (goalMin * 60f)).coerceIn(0f, 1f)

    fun met(sec: Int, goalMin: Int): Boolean = goalMin > 0 && sec >= goalMin * 60

    /**
     * Days in a row at the goal, up to today. Today counts once it is met; until then the streak runs to
     * yesterday, so it does not read 0 every morning. [days] is seconds by day, "2026-12-23".
     */
    fun streak(days: Map<String, Int>, goalMin: Int, today: LocalDate): Int {
        if (goalMin <= 0) return 0
        var d = if (met(days[today.toString()] ?: 0, goalMin)) today else today.minusDays(1)
        var n = 0
        while (met(days[d.toString()] ?: 0, goalMin) && n < 3650) { n++; d = d.minusDays(1) }
        return n
    }

    /** The longest run of days at the goal there has been. */
    fun best(days: Map<String, Int>, goalMin: Int): Int {
        if (goalMin <= 0) return 0
        val met = days.filter { met(it.value, goalMin) }.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.sorted()
        var best = 0
        var run = 0
        var last: LocalDate? = null
        for (d in met) {
            run = if (last != null && last.plusDays(1) == d) run + 1 else 1
            best = maxOf(best, run)
            last = d
        }
        return best
    }

    /** "12 of 20 min today", "Goal met: 34 min today". */
    fun todayWords(sec: Int, goalMin: Int): String {
        val min = sec / 60
        return if (met(sec, goalMin)) "Goal met: $min min today" else "$min of $goalMin min today"
    }

    /** "5 days in a row", "1 day so far", or a nudge when there is none yet. */
    fun streakWords(streak: Int, best: Int): String = when {
        streak <= 0 -> "No streak yet. Reach your goal today to start one."
        streak == 1 -> "1 day at your goal" + bestPart(streak, best)
        else -> "$streak days in a row at your goal" + bestPart(streak, best)
    }

    private fun bestPart(streak: Int, best: Int) = if (best > streak) ". Best: $best" else if (streak >= 3) ". Your best yet" else ""

    /** The ring's middle: minutes still to go, or a tick once met. */
    fun ringText(sec: Int, goalMin: Int): String {
        if (met(sec, goalMin)) return "\u2713"
        val left = goalMin - sec / 60
        return left.coerceAtLeast(0).toString()
    }
}
