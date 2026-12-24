package app.obsilearn.data

import app.obsi.core.ObsiApp
import app.obsi.core.data.Cue
import app.obsi.core.export.Captions
import app.obsi.core.export.ExportDoc
import app.obsi.core.export.ExportNames
import app.obsi.core.export.ObsiFile
import app.obsilearn.obsidian.NoteBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The pure parts of Save and share in ObsiLearn: file endings and row names, captions from a transcript, a lesson or
 * a course as an [ExportDoc], where each lesson sits in a course zip and the zip's index, and the `.obsi` file of a
 * lesson both ways. No Android here, so all of it is tested on the computer. The sheet itself is ui/LearnExport.kt.
 */
object ExportParts {
    const val APP = "ObsiLearn"

    private val videoExt = setOf("mp4", "m4v", "mov", "mkv", "webm", "avi", "3gp", "wmv", "flv", "ts")
    private val audioExt = setOf("mp3", "m4a", "m4b", "aac", "ogg", "oga", "opus", "flac", "wav", "wma")

    /** A lesson file's ending, from its name or its address: "mp4", "mp3". From [Lesson.kind] when neither says. */
    fun mediaExt(lesson: Lesson): String = extOf(lesson.file, lesson.media) ?: if (lesson.kind == "video") "mp4" else "mp3"

    /** The ending a name or address ends in ("a.mp4?x=1" is "mp4"), or null. The first of [names] that has one wins. */
    fun extOf(vararg names: String): String? = names.asSequence()
        .map { n -> n.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast("%2F").substringAfterLast("%2f") }
        .map { it.substringAfterLast('.', "").lowercase(Locale.ROOT) }
        .firstOrNull { it.length in 2..4 && it.all { c -> c.isLetterOrDigit() } }

    /** The ending of the copy kept on the phone: sound taken out of a video is M4A, anything else keeps its own. */
    fun savedExt(lesson: Lesson, mode: String): String = if (mode == "audio" && lesson.kind == "video") "m4a" else mediaExt(lesson)

    /** True when [ext] is a sound file. */
    fun isAudio(ext: String) = ext.lowercase(Locale.ROOT) in audioExt

    /** True when [ext] is a video file. */
    fun isVideo(ext: String) = ext.lowercase(Locale.ROOT) in videoExt

    /** A media row's name: "Video (MP4)", "Audio (MP3)", "Episode audio (MP3)". */
    fun mediaLabel(kind: String, ext: String, episode: Boolean): String {
        val what = when {
            episode && !isVideo(ext) -> "Episode audio"
            episode -> "Episode video"
            kind == "video" && !isAudio(ext) -> "Video"
            else -> "Audio"
        }
        return "$what (${ext.uppercase(Locale.ROOT)})"
    }

    /** True when the sound of a video of [ext] can be kept on its own as an M4A without making it again. */
    fun soundAsM4a(ext: String) = ext.lowercase(Locale.ROOT) in setOf("mp4", "m4v", "mov", "3gp")

    /** Captions from a transcript's cues, tidied so no two show at once. */
    fun captionLines(cues: List<Cue>): List<Captions.Line> =
        Captions.tidy(cues.map { Captions.Line(it.start, it.start + it.dur, it.text) })

    /**
     * A lesson (or a lesson's file) as a document: its transcript in timed paragraphs with the highlights marked in
     * place, then every highlight with its note, time and colour. [lines] is empty when it has no transcript.
     * Each change of voice starts a paragraph, with the name in bold from [names] when you gave one.
     */
    fun lessonDoc(v: SavedVideo, course: String, module: String, lesson: Lesson?, lines: List<Captions.Line>, names: Map<String, String> = emptyMap()): ExportDoc {
        val meta = v.meta
        val file = meta.isFile
        val web = lesson?.media?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }.orEmpty()
        val courseName = course.ifBlank { meta.course.ifBlank { meta.author } }
        val marks = v.highlights.filter { it.text.isNotBlank() }.sortedWith(compareBy({ it.startSec }, { it.id })).map { h ->
            if (file) ExportDoc.Mark.of(h, place = placeLabel(meta, h.startSec), link = "obsilearn://file/${meta.id}?t=${h.startSec.toInt()}")
            else ExportDoc.Mark.of(h, timed = true)
        }
        val props = LinkedHashMap<String, String>()
        if (courseName.isNotBlank()) props["course"] = courseName
        val moduleName = module.ifBlank { meta.module }
        if (moduleName.isNotBlank() && moduleName != courseName) props["module"] = moduleName
        val length = lesson?.duration?.takeIf { it > 0 } ?: meta.durationSec
        if (!file && length > 0) props["length"] = ExportNames.clock(length.toDouble())
        return ExportDoc(
            title = meta.title,
            author = courseName,
            url = web.ifBlank { meta.url },
            date = lesson?.published ?: 0L,
            kind = when { file -> "document"; lesson?.guid?.isNotBlank() == true -> "podcast"; else -> "lesson" },
            app = APP,
            blocks = if (file) emptyList() else ExportDoc.timedParagraphs(lines, names = names),
            highlights = marks,
            tags = v.tags,
            link = meta.url,
            summary = lesson?.summary.orEmpty(),
            properties = props,
            timeLink = if (file) null else { t: Double -> NoteBuilder.timeLink(meta.id, t) },
            // A deep analysis links each point to its place: a lesson at its second, a file at its word.
            openAt = { t: Double -> if (file) "obsilearn://file/${meta.id}?t=${t.toInt()}" else NoteBuilder.timeLink(meta.id, t) },
        ).markBody()
    }

    /** How many highlights with words a lesson has. */
    fun marks(v: SavedVideo?): Int = v?.highlights?.count { it.text.isNotBlank() } ?: 0

    /**
     * A whole course's notes: per module and lesson, each highlight in its colour with its time and note, and the
     * highlights made in the lesson's files under it. [items] is the library by id; a file's item has the lesson as
     * its parent. Empty blocks when nothing in the course is highlighted.
     */
    fun courseDoc(course: Course, items: Map<String, SavedVideo>): ExportDoc {
        val files = items.values.filter { it.meta.isFile && marks(it) > 0 }.groupBy { it.meta.parent }
        val many = course.modules.count { m -> m.lessons.any { marks(items[it.id]) > 0 || files[it.id] != null } } > 1
        val blocks = ArrayList<ExportDoc.Block>()
        var count = 0
        fun add(h: app.obsi.core.data.Highlight, timed: Boolean) {
            val t = h.text.trim()
            blocks += ExportDoc.Block.Para(t, listOf(ExportDoc.Span(0, t.length, h.color, h.note)), at = if (timed) h.startSec else null)
            if (h.note.isNotBlank()) blocks += ExportDoc.Block.Quote(h.note.trim())
            count++
        }
        course.modules.forEach { m ->
            val here = m.lessons.filter { marks(items[it.id]) > 0 || files[it.id] != null }
            if (here.isEmpty()) return@forEach
            if (many) blocks += ExportDoc.Block.Heading(m.title, 2)
            here.forEach { l ->
                blocks += ExportDoc.Block.Heading(l.title, if (many) 3 else 2)
                items[l.id]?.highlights.orEmpty().filter { it.text.isNotBlank() }.sortedBy { it.startSec }.forEach { add(it, true) }
                files[l.id].orEmpty().sortedBy { it.meta.title.lowercase(Locale.ROOT) }.forEach { f ->
                    blocks += ExportDoc.Block.Heading(f.meta.title, if (many) 4 else 3)
                    f.highlights.filter { it.text.isNotBlank() }.sortedBy { it.startSec }.forEach { add(it, false) }
                }
            }
        }
        val done = course.lessons.count { items[it.id]?.done == true }
        return ExportDoc(
            title = course.title, kind = "course", app = APP, blocks = blocks,
            properties = linkedMapOf("lessons" to course.lessons.size.toString(), "done" to done.toString(), "highlights" to count.toString()),
        )
    }

    // ------------------------------------------------------------------ the course zip

    /**
     * Where each lesson goes in a course zip, without an ending: "01 Basics/03 First steps". A course of one module
     * has no folders. Numbers keep the course's order in any file app.
     */
    fun lessonPaths(course: Course): Map<String, String> {
        val many = course.modules.size > 1
        val out = LinkedHashMap<String, String>()
        val mw = course.modules.size.toString().length.coerceAtLeast(2)
        course.modules.forEachIndexed { mi, m ->
            val folder = if (many) num(mi + 1, mw) + " " + part(m.title).replace('.', '-') + "/" else ""
            val lw = m.lessons.size.toString().length.coerceAtLeast(2)
            m.lessons.forEachIndexed { li, l -> out[l.id] = folder + num(li + 1, lw) + " " + part(l.title) }
        }
        return out
    }

    /** The folder of a module in a course zip ("01 Basics/"), or "" for a course of one module. */
    fun moduleFolder(course: Course, m: Module): String {
        if (course.modules.size <= 1) return ""
        val mw = course.modules.size.toString().length.coerceAtLeast(2)
        return num(course.modules.indexOf(m) + 1, mw) + " " + part(m.title).replace('.', '-') + "/"
    }

    private fun num(n: Int, width: Int) = n.toString().padStart(width, '0')

    private fun part(s: String) = ExportNames.fileName(s, "").let { if (it == "Export") "Untitled" else it }

    /** One link on a lesson's line in the index: its name ("Video") and its path in the zip. */
    data class Link(val label: String, val path: String)

    /**
     * The zip's `index.md`, for Obsidian or any Markdown app: the course, then each module with its lessons, ticked
     * when done, with their length, highlights and links to their files in the zip. [links] gives each lesson's files.
     */
    fun indexMd(course: Course, items: Map<String, SavedVideo>, links: Map<String, List<Link>>, now: Long = System.currentTimeMillis()): String = buildString {
        val done = course.lessons.count { items[it.id]?.done == true }
        val total = course.lessons.size
        append("---\n")
        append("title: ").append(yaml(course.title)).append('\n')
        append("type: course\n")
        append("app: ").append(APP).append('\n')
        append("lessons: ").append(total).append('\n')
        append("done: ").append(done).append('\n')
        append("exported: ").append(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))).append('\n')
        append("---\n\n")
        append("# ").append(course.title.trim().ifEmpty { "Course" }).append("\n\n")
        val mods = course.modules.size
        append("$total lesson${if (total == 1) "" else "s"}")
        if (mods > 1) append(" in $mods modules")
        append(". $done done.\n\n")
        course.modules.forEach { m ->
            if (mods > 1) append("## ").append(m.title.trim()).append("\n\n")
            m.lessons.forEach { l ->
                val v = items[l.id]
                append(if (v?.done == true) "- [x] " else "- [ ] ")
                append(l.title.trim().replace("\n", " "))
                val bits = ArrayList<String>()
                val sec = l.duration.takeIf { it > 0 } ?: v?.meta?.durationSec ?: 0
                if (sec > 0) bits += ExportNames.clock(sec.toDouble())
                val n = marks(v)
                if (n > 0) bits += if (n == 1) "1 highlight" else "$n highlights"
                links[l.id].orEmpty().forEach { bits += "[${it.label}](${mdPath(it.path)})" }
                if (bits.isNotEmpty()) append(" · ").append(bits.joinToString(" · "))
                append('\n')
            }
            append('\n')
        }
    }.trimEnd() + "\n"

    /** The tag of a lesson's video or audio in a course zip, before its id: what a retry fetches again. */
    const val LESSON_TAG = "lesson:"

    /** The tag of any other fetched file in a course zip, before its path in the zip. */
    const val FILE_TAG = "file:"

    /**
     * What the course zip's row says when some of it could not be fetched, or null when all of it came:
     * "Saved 41 of 42 lessons. 1 could not be fetched." [lessons] is how many lessons with a video or audio the zip
     * tried, [missingLessons] how many of those failed, [missingFiles] how many other files (captions, PDFs) did.
     */
    fun partialNote(lessons: Int, missingLessons: Int, missingFiles: Int, podcast: Boolean = false): String? {
        if (missingLessons <= 0 && missingFiles <= 0) return null
        val noun = if (podcast) "episode" else "lesson"
        fun many(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
        val files = if (missingFiles > 0) many(missingFiles, "file") else ""
        if (missingLessons <= 0) {
            val saved = if (lessons > 0) "Saved every $noun. " else "Saved. "
            return saved + "$files could not be fetched."
        }
        val head = "Saved ${lessons - missingLessons} of ${many(lessons, noun)}."
        val tail = if (missingFiles > 0) "${many(missingLessons, noun)} and $files could not be fetched." else "$missingLessons could not be fetched."
        return "$head $tail"
    }

    /** A clip of a highlight starts this much before its first word and ends this much after its last. */
    const val CLIP_PAD = 0.5

    /** From and to of a clip of a highlight from [startSec] to [endSec], padded and kept inside [durationSec] when known. */
    fun clipTimes(startSec: Double, endSec: Double, durationSec: Int = 0): Pair<Double, Double> {
        val from = (startSec - CLIP_PAD).coerceAtLeast(0.0)
        var to = maxOf(endSec, startSec + 1.0) + CLIP_PAD
        if (durationSec > 0) to = to.coerceAtMost(durationSec.toDouble())
        return from to maxOf(to, from + 0.5)
    }

    /** A zip path as a Markdown link target: spaces and brackets escaped, slashes kept. */
    fun mdPath(path: String): String = path.split('/').joinToString("/") { p ->
        p.replace("%", "%25").replace(" ", "%20").replace("(", "%28").replace(")", "%29").replace("[", "%5B").replace("]", "%5D").replace("#", "%23")
    }

    private fun yaml(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""

    // ------------------------------------------------------------------ the .obsi file

    /** The name of a lesson's transcript inside its `.obsi` file. */
    const val TRANSCRIPT_ASSET = "transcript.json"

    /**
     * A lesson as a `.obsi` file's item. [publicMedia] is the lesson's web address when anyone may fetch it (a
     * pasted link, a podcast episode): with it, a phone without the course adds the lesson. Never a home server's
     * address or a drive file.
     */
    fun obsiItem(v: SavedVideo, course: String, module: String, lessonKind: String, publicMedia: String): ObsiFile.Item {
        val meta = v.meta
        return ObsiFile.Item(
            app = ObsiFile.appKey(ObsiApp.Learn),
            kind = if (meta.isFile) "file" else "lesson",
            id = meta.id,
            url = publicMedia.ifBlank { meta.url },
            title = meta.title,
            author = course,
            place = if (meta.isFile) ObsiFile.Place(word = v.positionSec.toInt()) else ObsiFile.Place(sec = v.positionSec),
            highlights = v.highlights,
            tags = v.tags,
            extra = buildJsonObject {
                if (course.isNotBlank()) put("course", course)
                if (module.isNotBlank()) put("module", module)
                if (lessonKind.isNotBlank()) put("kind", lessonKind)
                if (publicMedia.isNotBlank()) put("media", publicMedia)
                if (meta.isFile) { put("parent", meta.parent); put("ext", meta.ext) }
                if (meta.durationSec > 0) put("duration", meta.durationSec)
            },
        )
    }

    /** A text field of an item's [ObsiFile.Item.extra], or "". */
    fun extra(item: ObsiFile.Item, key: String): String = runCatching { item.extra?.get(key)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()

    /**
     * The lesson on this phone a `.obsi` file means: the same id, else the one lesson with its title in a course with
     * its course's name (two phones that read the same course from different places). Null when none, or when more
     * than one could be it.
     */
    fun findLesson(courses: List<Course>, item: ObsiFile.Item): String? {
        if (courses.any { c -> c.lessons.any { it.id == item.id } }) return item.id
        if (item.title.isBlank()) return null
        val courseName = extra(item, "course").ifBlank { item.author }
        val inCourse = courses.filter { courseName.isBlank() || it.title.trim().equals(courseName.trim(), true) }
        return inCourse.flatMap { it.lessons }.filter { it.title.trim().equals(item.title.trim(), true) }.map { it.id }.distinct().singleOrNull()
    }

    /**
     * [v] with what a `.obsi` file brings: its highlights that [v] does not have (by id; a removal here no longer
     * hides one sent again), and its tags. The place stays: the lesson opens at the file's place without moving yours.
     */
    fun withImported(v: SavedVideo, item: ObsiFile.Item): SavedVideo {
        val have = v.highlights.mapTo(HashSet()) { it.id }
        val add = item.highlights.filter { it.id.isNotBlank() && it.id !in have }
        val tags = (v.tags + item.tags).filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }
        if (add.isEmpty() && tags == v.tags) return v
        return v.copy(
            highlights = if (add.isEmpty()) v.highlights else (v.highlights + add).sortedWith(compareBy({ it.startSec }, { it.id })),
            goneHighlights = if (add.isEmpty()) v.goneHighlights else v.goneHighlights - add.map { it.id }.toSet(),
            tags = tags,
        )
    }

    /** Where to open a lesson from a `.obsi` file: its time (or word, for a file), or -1 for where you were. */
    fun openAt(item: ObsiFile.Item): Double = item.place?.sec ?: item.place?.word?.toDouble() ?: -1.0
}
