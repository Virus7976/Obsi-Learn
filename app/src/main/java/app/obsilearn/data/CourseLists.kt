package app.obsilearn.data

/** The courses page as plain rules: folders, sorting, and which lesson comes next. No Android in here. */
object CourseLists {
    /** A folder path as kept: parts without spaces at their ends, no empty parts, joined by "/". */
    fun clean(path: String): String = path.split('/').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("/")

    /** The last part of a folder path, for a row's name. */
    fun name(path: String): String = path.substringAfterLast('/')

    /** The folder a folder is in. Blank for one at the top. */
    fun parent(path: String): String = if ('/' in path) path.substringBeforeLast('/') else ""

    /** The folders right inside [at] (blank is the top), as full paths, and the courses right in it. */
    fun at(courses: List<Course>, at: String): Pair<List<String>, List<Course>> {
        val here = clean(at)
        val folders = LinkedHashSet<String>()
        val inside = ArrayList<Course>()
        for (c in courses) {
            val f = clean(c.folder)
            when {
                f == here -> inside += c
                here.isEmpty() -> folders += f.substringBefore('/')
                f.startsWith("$here/") -> folders += here + "/" + f.removePrefix("$here/").substringBefore('/')
            }
        }
        return folders.sortedWith(compareBy(Layout.natural) { it }) to inside
    }

    /** The courses in [path] and every folder under it. */
    fun under(courses: List<Course>, path: String): List<Course> {
        val p = clean(path)
        return courses.filter { val f = clean(it.folder); f == p || f.startsWith("$p/") }
    }

    /** Every folder there is, with the folders they are in, in a person's order. */
    fun allFolders(courses: List<Course>): List<String> {
        val out = HashSet<String>()
        for (c in courses) {
            var f = clean(c.folder)
            while (f.isNotEmpty()) { out += f; f = parent(f) }
        }
        return out.sortedWith(compareBy(Layout.natural) { it })
    }

    const val RECENT = "recent"
    const val TITLE = "title"
    const val PROGRESS = "progress"
    val sorts = listOf(RECENT to "Recent", TITLE to "Title", PROGRESS to "Progress")

    /**
     * The courses in the order picked: [RECENT] by the last time a lesson of it played, [TITLE] by name,
     * [PROGRESS] the furthest along first. Courses you finished go to the end, in the same order.
     */
    fun sort(courses: List<Course>, mode: String, lastPlayed: (Course) -> Long, fraction: (Course) -> Float, finished: (Course) -> Boolean): List<Course> {
        val sorted = when (mode) {
            TITLE -> courses.sortedWith(compareBy(Layout.natural) { it.title })
            PROGRESS -> courses.sortedWith(compareByDescending<Course> { fraction(it) }.thenBy { it.order })
            else -> courses.sortedWith(compareByDescending<Course> { lastPlayed(it) }.thenBy { it.order })
        }
        val (done, open) = sorted.partition(finished)
        return open + done
    }

    /**
     * The lesson to go on with. The one you played last, if it is not done. Else the first lesson not done
     * after it, and only then one before it. A lesson you peeked at once does not hold the spot for ever.
     */
    fun next(lessons: List<Lesson>, playedAt: (String) -> Long, done: (String) -> Boolean): Lesson? {
        val i = lessons.indices.filter { playedAt(lessons[it].id) > 0 }.maxByOrNull { playedAt(lessons[it].id) }
            ?: return lessons.firstOrNull { !done(it.id) }
        if (!done(lessons[i].id)) return lessons[i]
        return lessons.drop(i + 1).firstOrNull { !done(it.id) } ?: lessons.firstOrNull { !done(it.id) }
    }

    /** The first lesson after [id] that is not done, or null. What plays by itself when a lesson ends. */
    fun nextNotDone(lessons: List<Lesson>, id: String, done: (String) -> Boolean): Lesson? {
        val i = lessons.indexOfFirst { it.id == id }
        if (i < 0) return null
        return lessons.drop(i + 1).firstOrNull { !done(it.id) }
    }

    /** Every lesson from the start of the course to the last one picked. */
    fun upTo(lessons: List<Lesson>, picked: Set<String>): Set<String> {
        val last = lessons.indexOfLast { it.id in picked }
        return if (last < 0) picked else lessons.take(last + 1).mapTo(LinkedHashSet()) { it.id }
    }
}
