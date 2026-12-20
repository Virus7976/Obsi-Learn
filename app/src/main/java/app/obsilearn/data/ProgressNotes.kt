package app.obsilearn.data

import app.obsi.core.data.Transcripts
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.obsi.core.data.AppSettings

/**
 * Course progress as one Markdown note per course, in your vault. Your vault sync (Obsidian Sync,
 * Syncthing, or any other) carries it to your other phones and to a desktop app.
 *
 * Each lesson is a checkbox line. Tick it in Obsidian and the app counts the lesson as done.
 * A hidden comment on each line keeps the place in the lesson and when it was saved, so two
 * phones agree: done is kept from either side, and the newer place wins.
 * Anything you write under the end line is yours and stays.
 */
object ProgressNotes {
    const val END = "%% Write your own notes below this line. ObsiLearn keeps them. %%"

    /** One lesson's line: done, the place, when it played, and when done or not done was last set (0: an older note). */
    data class Mark(val done: Boolean, val pos: Double, val at: Long, val changed: Long = 0L)

    private val line = Regex("""^\s*- \[( |x|X)\] .*?<!-- ol:(\w+) pos=(\d+(?:\.\d+)?) at=(\d+)(?: d=(\d+))? -->\s*$""")

    /** Reads the marks out of a note. Lines you added by hand without a mark are skipped. */
    fun parse(text: String): Map<String, Mark> {
        val out = HashMap<String, Mark>()
        for (l in text.lineSequence()) {
            if (l.trim() == END) break
            val m = line.find(l) ?: continue
            out[m.groupValues[2]] = Mark(m.groupValues[1] != " ", m.groupValues[3].toDouble(), m.groupValues[4].toLong(), m.groupValues[5].toLongOrNull() ?: 0L)
        }
        return out
    }

    private val roundLine = Regex("""(?m)^round: (\d+)\s*$""")

    /** The round the note is on. 1 for a note from before rounds. */
    fun round(text: String): Int = roundLine.find(text.substringBefore("\n---\n\n", text))?.groupValues?.get(1)?.toIntOrNull() ?: 1

    /** What you wrote under the end line. When the end line was edited or taken out: everything after the last lesson line. */
    fun tail(text: String): String = keep(text).orEmpty()

    /**
     * What a new note must keep of [text]. Null when the note has neither the end line nor a lesson line, so
     * there is no telling which part is yours: then the note is not written over at all.
     */
    fun keep(text: String): String? {
        if (text.isBlank()) return ""
        val i = text.indexOf(END)
        if (i >= 0) return text.substring(i + END.length).trimStart('\n', '\r')
        val lines = text.lines()
        val last = lines.indexOfLast { line.containsMatchIn(it) }
        if (last < 0) return null
        return lines.drop(last + 1).joinToString("\n").trim('\n', '\r')
    }

    /** A mark from a note taken into a lesson's saved state: what a pull does, and what a write does before it writes. */
    fun take(v: SavedVideo, m: Mark, now: Long = System.currentTimeMillis()): SavedVideo = v.copy(
        doneAt = if (!m.done) 0L else if (v.done) v.doneAt else m.changed.takeIf { it > 0 } ?: now,
        doneChangedAt = if (m.done != v.done) m.changed else v.doneChangedAt,
        positionSec = m.pos, playedAt = m.at,
    )

    fun fileName(course: Course): String = course.title.replace(Regex("""[\\/:*?"<>|#^\[\]]"""), " ").replace(Regex("\\s+"), " ").trim().ifBlank { "Course" }

    /** The whole note. [videos] are the lessons' saved state, by id. */
    fun render(course: Course, videos: Map<String, SavedVideo>, tail: String, now: Long, rounds: CourseRounds = CourseRounds()): String = buildString {
        // Highlights in a lesson's PDFs and documents count for that lesson.
        val fileMarks = videos.values.filter { it.meta.isFile }.groupBy { it.meta.parent }.mapValues { (_, l) -> l.sumOf { it.highlights.size } }
        val all = course.lessons
        val done = all.count { videos[it.id]?.done == true }
        val pct = if (all.isEmpty()) 0 else done * 100 / all.size
        append("---\n")
        // These keys let you find the notes, or leave them out: -tag:#obsilearn in search, or type in Bases.
        append("type: obsilearn-progress\n")
        append("obsilearn: ").append(course.id).append('\n')
        append("course: \"").append(course.title.replace("\"", "'")).append("\"\n")
        append("lessons: ").append(all.size).append('\n')
        append("done: ").append(done).append('\n')
        append("progress: ").append(pct).append('\n')
        append("round: ").append(rounds.current).append('\n')
        append("updated: ").append(java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().withNano(0)).append('\n')
        append("tags:\n  - obsilearn/progress\n")
        append("---\n\n")
        append("# ").append(course.title).append("\n\n")
        if (rounds.current > 1) append("Round ").append(rounds.current).append(": ")
        append("**").append(done).append(" of ").append(all.size).append(" lessons done** (").append(pct).append("%)\n")
        if (rounds.past.isNotEmpty()) append('\n')
        for (r in rounds.past.reversed()) append("- Round ").append(r.n).append(": ").append(r.done).append(" of ").append(r.total)
            .append(" done, ").append(day(r.started)).append(" to ").append(day(r.finished)).append('\n')
        for (m in course.modules) {
            if (m.lessons.isEmpty()) continue
            append("\n## ").append(m.title).append("\n\n")
            for (l in m.lessons) {
                val v = videos[l.id]
                val pos = v?.positionSec ?: 0.0
                append("- [").append(if (v?.done == true) "x" else " ").append("] ")
                append("[").append(l.title.replace("[", "(").replace("]", ")")).append("](obsilearn://lesson/").append(l.id)
                if (pos >= 5 && v?.done != true) append("?t=").append(pos.toInt())
                append(")")
                if (pos >= 5 && v?.done != true) append(" · ").append(Transcripts.formatTime(pos))
                val n = (v?.highlights?.size ?: 0) + (fileMarks[l.id] ?: 0)
                if (n > 0) append(" · ").append(n).append(if (n == 1) " highlight" else " highlights")
                val w = rounds.times(l.id)
                if (w > 1) append(" · watched ").append(w).append(" times")
                append(" <!-- ol:").append(l.id).append(" pos=").append(pos.toInt()).append(" at=").append(v?.playedAt ?: 0L)
                val d = v?.doneChanged ?: 0L
                if (d > 0) append(" d=").append(d)
                append(" -->\n")
            }
        }
        append("\n").append(END).append("\n")
        if (tail.isNotBlank()) append("\n").append(tail.trimEnd()).append("\n")
    }

    /**
     * What to change in the library after reading a note. Returns lesson id to the mark to take, only for changes.
     *
     * Done and not done: the newer change wins. A box ticked or unticked by hand in Obsidian keeps the time the
     * app wrote, so a box that differs at the same time was changed there, and that counts too. A change made
     * here after the note was written is newer, so a note that is a few seconds behind never undoes it.
     * An older note without times can only tick a lesson, never untick it. The place: the later one wins.
     */
    fun merge(marks: Map<String, Mark>, videos: Map<String, SavedVideo>, now: Long = System.currentTimeMillis()): Map<String, Mark> {
        val out = HashMap<String, Mark>()
        for ((id, m) in marks) {
            val v = videos[id] ?: continue
            val here = v.doneChanged
            val flip = m.done != v.done && when {
                m.changed == 0L -> m.done && !v.done
                else -> m.changed >= here
            }
            val newer = m.at > v.playedAt && kotlin.math.abs(m.pos - v.positionSec) >= 1
            if (!flip && !newer) continue
            val done = if (flip) m.done else v.done
            // A hand edit has no time of its own: it happened now.
            val changed = if (flip) (if (m.changed > here) m.changed else now) else v.doneChangedAt
            out[id] = Mark(done, if (newer) m.pos else v.positionSec, if (newer) m.at else v.playedAt, changed)
        }
        return out
    }

    /**
     * The note's file name for each course, by course id, without ".md". Two courses with the same name get
     * a short piece of their id, so they never share one note.
     */
    fun names(courses: List<Course>): Map<String, String> {
        val base = courses.associate { it.id to fileName(it) }
        val clash = base.values.groupingBy { it.lowercase() }.eachCount()
        return base.mapValues { (id, n) -> if ((clash[n.lowercase()] ?: 0) > 1) n + " " + id.take(6) else n }
    }

    private val idLine = Regex("""(?m)^obsilearn: (\w+)\s*$""")

    /** The course id a note says it is for, from its properties. Null for a note that is not a course note. */
    fun idOf(text: String): String? = idLine.find(text.substringBefore("\n---\n", text))?.groupValues?.get(1)

    // ---------- the vault ----------

    private fun day(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()

    /** The notes folder, or null when there is no vault folder. [courses] are all the courses that get a note. */
    fun folder(context: Context, s: AppSettings, folder: String, create: Boolean, courses: List<Course>): Folder? =
        runCatching { app.obsi.core.obsidian.VaultNotes.folder(context, s, folder, create) }.getOrNull()?.let { Folder(context, it, names(courses)) }

    /** Which course a note file is for, by its address. A note's course never changes, so it is read once. */
    private val idByUri = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * The notes folder, listed once for a whole pass over the courses, not once per course.
     * A course whose note is under another name (renamed, or a name clash came or went) gets it moved.
     */
    class Folder internal constructor(private val context: Context, private val dir: DocumentFile, private val names: Map<String, String>) {
        private val files: HashMap<String, DocumentFile> by lazy {
            dir.listFiles().filter { it.isFile && it.name != null }.associateByTo(HashMap()) { it.name!!.lowercase() }
        }

        /** Notes no course is named after, by the course id they say they are for. Read only when one is missing. */
        private val strays: HashMap<String, DocumentFile> by lazy {
            val taken = names.values.mapTo(HashSet()) { "$it.md".lowercase() }
            val out = HashMap<String, DocumentFile>()
            for ((n, f) in files) {
                if (!n.endsWith(".md") || n in taken) continue
                val key = f.uri.toString()
                // A note that is not a course note is kept as "", so it is not read again on the next pass.
                val id = idByUri[key] ?: (runCatching { readText(f)?.let(::idOf) }.getOrNull() ?: "").also { idByUri[key] = it }
                if (id.isNotEmpty()) out[id] = f
            }
            out
        }

        fun nameOf(course: Course): String = names[course.id] ?: fileName(course)

        /** The course's note, moved to its name first when it was under another one. */
        fun file(course: Course): DocumentFile? {
            val name = nameOf(course) + ".md"
            files[name.lowercase()]?.let { return it }
            val old = strays.remove(course.id) ?: return null
            files.remove(old.name?.lowercase())
            if (runCatching { old.renameTo(name) }.getOrDefault(false)) files[name.lowercase()] = old
            return old
        }

        private fun readText(f: DocumentFile): String? = context.contentResolver.openInputStream(f.uri)?.bufferedReader()?.use { it.readText() }

        fun read(course: Course): String? = runCatching { file(course)?.let(::readText) }.getOrNull()

        /** How a write went. Later: not now (the library or the note is not in step yet); it is tried again. */
        enum class Wrote { Ok, Later, Failed }

        /**
         * Writes the note, keeping what you wrote under the end line.
         *
         * The note may have changed since the app last wrote it: a box ticked in Obsidian, another phone's place.
         * Those are merged in first, and handed to [taken] so the library takes them too, so a write never undoes
         * them. A note another phone already started a new round in is left alone: a pull takes that round first.
         * [skip] is a lesson that keeps its own state (the one playing now).
         */
        fun write(
            course: Course, videos: Map<String, SavedVideo>, rounds: CourseRounds = CourseRounds(),
            skip: String? = null, taken: (Map<String, Mark>) -> Unit = {},
        ): Wrote = runCatching {
            // A lesson the library has no place for yet would be written as not done: wait for the library.
            if (course.lessons.any { videos[it.id] == null }) return Wrote.Later
            // After a long gap with no sync, GitSync pulls first, so the note read here has the computer's ticks.
            app.obsi.core.obsidian.GitSync.beforeWrite(context)
            val existing = file(course)
            val old = existing?.let(::readText).orEmpty()
            var mine = videos
            if (old.isNotEmpty()) {
                val noteRound = round(old)
                if (noteRound > rounds.current) return Wrote.Later
                if (noteRound == rounds.current) {
                    val changes = merge(parse(old), videos).filterKeys { it != skip }
                    if (changes.isNotEmpty()) {
                        mine = videos + changes.mapValues { (id, m) -> take(videos.getValue(id), m) }
                        taken(changes)
                    }
                }
            }
            val kept = keep(old) ?: return Wrote.Failed.also { unreadable = nameOf(course) }
            val text = render(course, mine, kept, System.currentTimeMillis(), rounds)
            // The same lessons, the same marks: no write, so the vault sync has nothing to send.
            if (old.isNotEmpty() && old.substringAfter("\n---\n") == text.substringAfter("\n---\n")) return Wrote.Ok
            val name = nameOf(course) + ".md"
            val f = existing ?: dir.createFile("application/octet-stream", name)?.also { files[name.lowercase()] = it } ?: return Wrote.Failed
            context.contentResolver.openOutputStream(f.uri, "wt")!!.bufferedWriter().use { it.write(text) }
            app.obsi.core.obsidian.GitSync.wrote(context)
            Wrote.Ok
        }.getOrDefault(Wrote.Failed)

        /** The last note left alone because its lesson lines and end line were gone, so nothing in it was safe to replace. */
        var unreadable: String? = null
            private set
    }
}
