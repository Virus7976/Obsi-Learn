package app.obsilearn.data

/**
 * The highlights of one course: what belongs to it, and in what order. A lesson's file (a PDF, slides) has
 * its own highlights; they belong to the lesson the file sits with, and come right after that lesson's.
 */
object CourseHighlights {
    /** Each lesson id with its place in the course, first lesson 0. A lesson listed twice keeps its first place. */
    fun order(lessonIds: List<String>): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        lessonIds.forEachIndexed { i, id -> if (id !in out) out[id] = i }
        return out
    }

    /** The place of an item in the course: a lesson's own, or for a file, its lesson's. Null when not in it. */
    fun placeOf(order: Map<String, Int>, id: String, parent: String): Int? =
        order[id] ?: parent.takeIf { it.isNotBlank() }?.let { order[it] }

    /** "No highlights", "1 highlight", "12 highlights". */
    fun count(n: Int): String = when (n) {
        0 -> "No highlights"
        1 -> "1 highlight"
        else -> "$n highlights"
    }
}
