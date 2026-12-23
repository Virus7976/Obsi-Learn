package app.obsilearn.data

import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * How much of a course is left, and when you will likely finish it at the pace you keep.
 * Lessons whose length is not known yet count at the average of the ones that are known, and the answer
 * then says "about". Too little known gives no time at all, never a made-up one.
 */
object CoursePace {
    data class Left(
        /** Seconds still to play, at the course's speed. */
        val seconds: Long,
        /** Lessons not done yet. */
        val lessons: Int,
        /** False when some lengths were guessed from the others. */
        val exact: Boolean,
    )

    /**
     * What is left of [lessons]: each not done, minus the part already heard. [length] is the lesson's length in
     * seconds (0 when not known), [heard] the seconds already heard, [done] true for a done lesson. Null when
     * nothing is left, or when under a third of the lengths left are known.
     */
    fun left(
        lessons: List<Lesson>,
        speed: Float,
        length: (Lesson) -> Int,
        heard: (Lesson) -> Double,
        done: (Lesson) -> Boolean,
    ): Left? {
        val todo = lessons.filter { !done(it) && it.media.isNotBlank() }
        if (todo.isEmpty()) return null
        val known = todo.map { length(it) }.filter { it > 0 }
        if (known.isEmpty() || known.size * 3 < todo.size) return null
        val average = known.average()
        var total = 0.0
        todo.forEach { l ->
            val len = length(l).takeIf { it > 0 }?.toDouble() ?: average
            total += (len - heard(l).coerceIn(0.0, len)).coerceAtLeast(0.0)
        }
        val s = speed.takeIf { it > 0.1f } ?: 1f
        return Left((total / s).roundToLong(), todo.size, known.size == todo.size)
    }

    private const val DAY = 24L * 60 * 60 * 1000
    /** How far back the pace looks. */
    const val WINDOW_DAYS = 21

    /**
     * When the [left] lessons will likely be done, from the days lessons of this course were finished
     * ([doneTimes], ms). Needs at least three finished in the last three weeks; null otherwise, or when it
     * would take over a year. At most one lesson counts per minute: marking a whole module done stamps its
     * lessons all at once, and that is one tap, not a pace.
     */
    fun finishBy(doneTimes: List<Long>, left: Int, now: Long): Long? {
        if (left <= 0) return null
        val recent = doneTimes.filter { it in (now - WINDOW_DAYS * DAY)..now }.distinctBy { it / 60_000L }
        if (recent.size < 3) return null
        // From the first of them to now, but never under a week, so one busy evening is not a pace.
        val days = ((now - recent.min()).toDouble() / DAY).coerceAtLeast(7.0)
        val perDay = recent.size / days
        val need = ceil(left / perDay).toLong()
        if (need > 365) return null
        return now + need * DAY
    }

    /** "3 h 20 min", "45 min", "under a minute". */
    fun words(seconds: Long): String {
        val m = ((seconds + 30) / 60)
        return when {
            seconds < 60 -> "under a minute"
            m < 60 -> "$m min"
            m % 60 == 0L -> "${m / 60} h"
            else -> "${m / 60} h ${m % 60} min"
        }
    }

    /** "3 h 20 min left", "about 3 h left", with the speed when it is not 1x. */
    fun leftWords(l: Left, speed: Float): String {
        val time = words(l.seconds)
        val at = if (speed > 0.1f && kotlin.math.abs(speed - 1f) > 0.01f) " at " + app.obsi.core.player.PlayerRules.speedText(speed) else ""
        return (if (l.exact) "" else "about ") + time + " left" + at
    }
}

/** Keeps the next lessons of what you are playing on the phone, so the next one plays with no network. */
object SaveAhead {
    /** How many lessons ahead are kept. */
    const val COUNT = 2

    /**
     * The next [count] lessons after [currentId] in [lessons] that play something, are not done and are
     * not on the phone yet. Empty when [currentId] is not in the list.
     */
    fun pick(lessons: List<Lesson>, currentId: String, done: (String) -> Boolean, saved: (String) -> Boolean, count: Int = COUNT): List<String> {
        val i = lessons.indexOfFirst { it.id == currentId }
        if (i < 0) return emptyList()
        return lessons.drop(i + 1).asSequence()
            .filter { it.media.isNotBlank() && !done(it.id) }
            .take(count)
            .filter { !saved(it.id) }
            .map { it.id }
            .toList()
    }
}

/** Clears lessons you finished a while ago off the phone. They can always be saved again. */
object TidySaves {
    const val DAYS = 7
    private const val DAY = 24L * 60 * 60 * 1000

    /**
     * The saved lessons (ids of [saved]) finished over [days] ago and not played since. Lessons in [keep]
     * (playing now, in the queue, private) stay. A lesson the library does not know stays too.
     */
    fun due(saved: Collection<String>, byId: Map<String, SavedVideo>, keep: Set<String>, now: Long, days: Int = DAYS): List<String> {
        val before = now - days * DAY
        return saved.filter { id ->
            val v = byId[id] ?: return@filter false
            id !in keep && v.done && v.doneAt in 1L until before && v.playedAt < before
        }
    }

    /** "Cleared 3 watched lessons, 420 MB". */
    fun said(n: Int, mb: Double): String {
        val size = when {
            mb < 1 -> ""
            mb >= 1024 -> ", %.1f GB".format(mb / 1024)
            else -> ", %.0f MB".format(mb)
        }
        return "Cleared " + (if (n == 1) "1 watched lesson" else "$n watched lessons") + size
    }
}
