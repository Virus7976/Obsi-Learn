package app.obsilearn.data

import app.obsi.core.data.Line

/** Small decisions of the lesson screen, as plain functions, so they can be tested without a phone. */
object LessonSteps {
    /** The item [step] places from [id] in [list] (-1 the one before, 1 the one after). Null at either end or when [id] is not there. */
    fun <T> step(list: List<T>, id: String, step: Int, idOf: (T) -> String): T? {
        val i = list.indexOfFirst { idOf(it) == id }
        if (i < 0) return null
        return list.getOrNull(i + step)
    }

    /**
     * The caption line for [sec]: the last line that started by then, while it is still being said
     * (up to [linger] seconds after its end). Null in a pause. [lines] are in time order.
     */
    fun captionAt(lines: List<Line>, sec: Double, linger: Double = 1.5): String? {
        if (lines.isEmpty()) return null
        var lo = 0
        var hi = lines.lastIndex
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].start <= sec) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        val line = lines.getOrNull(found) ?: return null
        return line.text.takeIf { sec <= line.end + linger }
    }

    /** The index of the chapter to show first in the list: the one playing, or the first. */
    fun chapterToShow(activeChapter: Int, count: Int): Int = if (activeChapter in 0 until count) activeChapter else 0
}
