package app.obsilearn.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.obsi.core.data.SpeakerNames
import app.obsi.core.data.TranscriptData
import app.obsi.core.export.Captions
import app.obsi.core.export.ChunkDownload
import app.obsi.core.export.ExportNames
import app.obsi.core.export.ExportOption
import app.obsi.core.export.analyzeOptions
import app.obsi.core.export.ANALYZE_GROUP
import app.obsi.core.export.AnalyzeSheet
import app.obsi.core.export.ExportPanel
import app.obsi.core.export.ExportPictures
import app.obsi.core.export.ExportSave
import app.obsi.core.export.HighlightExport
import app.obsi.core.export.RangeClip
import app.obsi.core.data.Highlight
import app.obsi.core.export.ExportSheet
import app.obsi.core.export.ExportZip
import app.obsi.core.export.MediaJoin
import app.obsi.core.export.ObsiFile
import app.obsi.core.export.exportPartly
import app.obsi.core.ui.SheetOrigin
import app.obsilearn.ObsiLearnApp
import app.obsilearn.data.Course
import app.obsilearn.data.ExportParts
import app.obsilearn.data.Lesson
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.Source
import app.obsilearn.data.VideoMeta
import app.obsilearn.obsidian.AutoClip
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import app.obsi.core.export.AnalyzePanel

/**
 * Save and share in ObsiLearn: one sheet (core's [ExportSheet]) for a lesson, a lesson's file, a podcast episode or a
 * whole course, and the `.obsi` file both ways.
 *
 * - A lesson: its video or audio (the copy on the phone, or fetched from its source: a ranged download for anything
 *   on the web, a plain read for the phone's folders and shares), the sound alone as M4A, its files, captions (SRT,
 *   VTT), the transcript and the highlights as Markdown, PDF, EPUB, web page and text, the `.obsi` file, and its note
 *   in Obsidian.
 * - A course: everything in one zip with an `index.md`, the notes alone as a zip for Obsidian, the course's
 *   highlights as one document, and every lesson's note in Obsidian.
 *
 * Reached from the lesson's ⋮ menu and the course's ⋮ menu ([lesson], [course], shown by [Host] at the app's root),
 * and from a lesson's or episode's actions sheet ([LessonExportPanel], a step inside that sheet). The pure parts are
 * in data/ExportParts.kt.
 */
object LearnExport {
    private sealed interface Target {
        data class Lesson(val id: String) : Target
        data class Course(val id: String) : Target
    }

    /** [analyze]: only the Analyze rows, as the Analyze sheet (⋮ › Analyze…). */
    private class Ask(val target: Target, val origin: SheetOrigin?, val analyze: Boolean = false)

    /** The rows of one sheet, and the title it shows and names its files by. Empty options: nothing to save. */
    private class Built(val title: String, val options: List<ExportOption>)

    private var ask by mutableStateOf<Ask?>(null)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    /** Opens the sheet for one lesson, or one lesson's file. [origin] is the menu row or button it grows from. */
    fun lesson(id: String, origin: SheetOrigin? = null) { ask = Ask(Target.Lesson(id), origin) }

    /** Opens the Analyze sheet for one lesson: your highlights, deep analysis and past analyses. */
    fun analyze(id: String, origin: SheetOrigin? = null) { ask = Ask(Target.Lesson(id), origin, analyze = true) }

    /** Opens the sheet for a whole course or podcast show. */
    fun course(id: String, origin: SheetOrigin? = null) { ask = Ask(Target.Course(id), origin) }

    /** The sheet [lesson] and [course] open. Once, at the app's root, inside LocalApp. */
    @Composable
    fun Host() {
        val a = ask ?: return
        val app = LocalApp.current
        val ctx = LocalContext.current
        val built by produceState<Built?>(null, a) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    when (val t = a.target) {
                        is Target.Lesson -> lessonOptions(app, t.id)
                        is Target.Course -> courseOptions(app, t.id)
                    }
                }.getOrElse { Built("", emptyList()) }
            }
        }
        val got = built ?: return
        val b = if (a.analyze) Built(got.title, got.options.filter { it.group == ANALYZE_GROUP }) else got
        if (b.options.isEmpty()) {
            LaunchedEffect(a) {
                if (ask === a) ask = null
                Toast.makeText(ctx, if (a.analyze) "This lesson has no words or highlights to analyze yet." else "There is nothing to save here yet.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (a.analyze) {
            AnalyzeSheet(b.title, b.options, onDismiss = { if (ask === a) ask = null }, origin = a.origin)
            return
        }
        ExportSheet(title = b.title, options = b.options, onDismiss = { if (ask === a) ask = null }, origin = a.origin)
    }

    /** The same rows as a step inside another sheet (a lesson's actions), with a back arrow. */
    @Composable
    internal fun LessonExportPanel(videoId: String, onBack: () -> Unit) {
        val app = LocalApp.current
        val built by produceState<Built?>(null, videoId) {
            value = withContext(Dispatchers.IO) { runCatching { lessonOptions(app, videoId) }.getOrElse { Built("", emptyList()) } }
        }
        val b = built
        when {
            b == null -> Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            b.options.isEmpty() -> Text(
                "There is nothing to save here yet.", Modifier.padding(24.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> ExportPanel(b.title, b.options, onBack = onBack)
        }
    }

    /** Only the Analyze rows, as a step inside a lesson's hold menu, with a back arrow. */
    @Composable
    internal fun LessonAnalyzePanel(videoId: String, onBack: () -> Unit) {
        val app = LocalApp.current
        val built by produceState<Built?>(null, videoId) {
            value = withContext(Dispatchers.IO) { runCatching { lessonOptions(app, videoId) }.getOrElse { Built("", emptyList()) } }
        }
        val b = built
        if (b == null) Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else AnalyzePanel(b.title, b.options, onBack)
    }

    // ------------------------------------------------------------------ a lesson

    /** Every row for one lesson, an episode or a lesson's file. Reads the transcript: call off the main thread. */
    private fun lessonOptions(app: ObsiLearnApp, id: String): Built {
        val here = app.courses.find(id)
        val v = app.library.get(id) ?: here?.let { (c, m, l) ->
            SavedVideo(meta = VideoMeta(id = l.id, title = l.title, author = c.title, course = c.title, module = m.title, link = "obsilearn://lesson/${l.id}", durationSec = l.duration))
        } ?: return Built("", emptyList())
        val meta = v.meta
        val isFile = meta.isFile
        val owner = if (isFile) app.courses.find(meta.parent) else here
        val course = owner?.first
        val module = owner?.second
        val lesson = if (isFile) null else here?.third
        val title = meta.title.ifBlank { lesson?.title.orEmpty() }.ifBlank { "Lesson" }
        val sid = course?.sourceId.orEmpty()
        val source = course?.let { app.courses.source(it.sourceId) }
        val episode = source?.kind == "feed"
        val key = Integer.toHexString(id.hashCode())
        val transcript = if (isFile) null else app.library.loadTranscript(id)
        val lines = ExportParts.captionLines(transcript?.cues.orEmpty())
        val out = ArrayList<ExportOption>()

        // The video or audio, as it is.
        if (lesson != null && lesson.media.isNotBlank()) {
            val ext = ExportParts.mediaExt(lesson)
            val group = if (lesson.kind == "video" && !ExportParts.isAudio(ext)) "Video" else "Audio"
            val icon = if (group == "Video") Icons.Rounded.Movie else Icons.Rounded.Headphones
            val label = ExportParts.mediaLabel(lesson.kind, ext, episode)
            // "Save it" keeps the whole file as "video", even for a sound lesson; a sound lesson saved as sound is whole too.
            val whole = offlineFile(app, id, "video") ?: if (lesson.kind != "video") offlineFile(app, id, "audio") else null
            out += if (whole != null) ExportOption.file("media", label, "The copy saved on this phone", whole, name = title, icon = icon, group = group, ext = ext)
            else original(app, "media", label, aboutSource(source, lesson.media), ext, sid, lesson.media, lesson.size, title, group, icon)
            if (group == "Video") {
                val sound = offlineFile(app, id, "audio")
                if (sound != null) out += ExportOption.file("sound", "Sound only (M4A)", "Saved on this phone. Small, for listening", sound, name = title, icon = Icons.Rounded.Headphones, group = "Audio", ext = "m4a")
                else if (ExportParts.soundAsM4a(ext)) out += soundRow(app, key, title, ext, sid, lesson)
            }
        }

        // A lesson's file (a PDF, a page) as it is.
        if (isFile && meta.file.isNotBlank()) {
            val ext = meta.ext.ifBlank { ExportParts.extOf(meta.file) ?: "" }.ifBlank { "bin" }
            out += ExportOption(
                "file", "Original file (${ext.uppercase()})", "The file as it is", Icons.AutoMirrored.Rounded.InsertDriveFile, ext,
                name = title, group = "File",
            ) { _, o, progress -> ExportOption.copy(withContext(Dispatchers.IO) { app.localFile(sid, meta.file) }, o, progress) }
        }

        // The lesson's own files: one as it is, more in a zip.
        if (lesson != null && course != null) {
            val files = course.filesOf(id)
            if (files.size == 1) {
                val (uri, t, ext) = files.first()
                out += ExportOption(
                    "files", "${t.ifBlank { "File" }} (${ext.uppercase()})", "The file that comes with this lesson", Icons.Rounded.AttachFile, ext,
                    name = t.ifBlank { title }, group = "Files",
                ) { _, o, progress -> ExportOption.copy(withContext(Dispatchers.IO) { app.localFile(sid, uri) }, o, progress) }
            } else if (files.size > 1) {
                out += ExportOption.zip("files", "Lesson files (zip)", "All ${files.size} files of this lesson", "$title files", group = "Files") { _ ->
                    files.map { (uri, t, ext) ->
                        ExportZip.Entry(safe(t.ifBlank { "File" }) + if (ext.isBlank()) "" else ".$ext") { o ->
                            withContext(Dispatchers.IO) { app.localFile(sid, uri) }.inputStream().use { copyStream(it, o, -1) {} }
                        }
                    }
                }
            }
        }

        // Captions: from the transcript, or the caption file the lesson came with.
        if (lines.isNotEmpty()) out += ExportOption.captions(lines, name = title)
        else if (lesson != null && lesson.subs.isNotBlank()) {
            val sx = ExportParts.extOf(lesson.subs) ?: "srt"
            out += ExportOption(
                "subs", "Captions (${sx.uppercase()})", "The caption file that came with the lesson", Icons.Rounded.ClosedCaption, sx,
                name = title, group = "Captions",
            ) { ctx, o, progress -> fetchTo(app, ctx, sid, lesson.subs, 0, "subs-$key", o, progress) }
        }

        // The transcript with the highlights marked, and the highlights alone.
        val n = ExportParts.marks(v)
        if (lines.isNotEmpty() || n > 0) {
            val doc = ExportParts.lessonDoc(v, course?.title.orEmpty(), module?.title.orEmpty(), lesson, lines, SpeakerNames.get(app).of(v.meta.id))
            if (lines.isNotEmpty()) out += ExportOption.document(doc, group = "Transcript", pictures = null)
            if (n > 0) out += ExportOption.document(
                doc.onlyHighlights().copy(title = "$title highlights"), group = if (n == 1) "Highlight" else "Highlights", prefix = "hl-", pictures = null,
            )
            out += analyzeOptions(app, doc, itemKey = "learn:$id")
        }

        // Obsi: the .obsi file, and the note in the vault.
        val publicMedia = lesson?.media?.takeIf {
            (source?.kind == "links" || source?.kind == "feed") && (it.startsWith("http://", true) || it.startsWith("https://", true))
        }.orEmpty()
        val item = ExportParts.obsiItem(v, course?.title.orEmpty(), module?.title.orEmpty(), lesson?.kind.orEmpty(), publicMedia)
        val assets = transcript?.takeIf { it.cues.isNotEmpty() }
            ?.let { listOf(ObsiFile.Asset.bytes(ExportParts.TRANSCRIPT_ASSET, json.encodeToString(TranscriptData.serializer(), it).toByteArray(Charsets.UTF_8))) }
            .orEmpty()
        out += ExportOption.obsi(item, assets)
        if (n > 0) out += ExportOption.action(
            "obsidian", "Note in Obsidian", "Saves the note with your highlights to ${app.notesFolder()}", Icons.Rounded.Diamond, group = "Obsi",
        ) { _ -> noteInObsidian(app, id) }
        return Built(title, out)
    }

    /** The lesson's file fetched from its source and saved as it is. Its size shows when the source says. */
    private fun original(
        app: ObsiLearnApp, id: String, label: String, about: String, ext: String, sourceId: String, uri: String, size: Long,
        name: String, group: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    ) = ExportOption(
        id, label, about, icon, ext, size = ExportNames.size(size.takeIf { it > 0 }), name = name, group = group,
        measure = if (size > 0) null else suspend { measure(app, sourceId, uri) },
    ) { ctx, out, progress -> fetchTo(app, ctx, sourceId, uri, size, "$id-" + Integer.toHexString(uri.hashCode()), out, progress) }

    /** The sound of an MP4 lesson alone, as an M4A, taken out without making it again. */
    private fun soundRow(app: ObsiLearnApp, key: String, title: String, ext: String, sourceId: String, lesson: Lesson) = ExportOption(
        "sound", "Sound only (M4A)", "Just the audio. Small, for listening anywhere", Icons.Rounded.Headphones, "m4a",
        name = title, group = "Audio",
    ) { ctx, out, progress ->
        val saved = offlineFile(app, lesson.id, "video")
        val whole = saved ?: ExportSave.workFile(ctx, "sound-src-$key.$ext")
        val m4a = ExportSave.workFile(ctx, "sound-$key.m4a")
        try {
            if (saved == null) fetchToFile(app, sourceId, lesson.media, lesson.size, whole) { progress(it * 0.85f) }
            val kind = withContext(Dispatchers.IO) { MediaJoin.audioOnly(whole, m4a, active = { isActive }) { progress(0.85f + it * 0.1f) } }
            if (kind != MediaJoin.Container.Mp4) throw IOException("The sound of this video cannot be saved as M4A.")
            ExportOption.copy(m4a, out) { progress(0.95f + it * 0.05f) }
            if (saved == null) ChunkDownload.discard(whole)
        } finally {
            m4a.delete()
            // A stopped download keeps its pieces beside the file, so the next tap goes on from there.
            if (saved == null) whole.delete()
        }
    }

    // ------------------------------------------------------------------ one highlight

    /**
     * Save and share for one highlight on the Highlights page: a clip of that moment (from the copy on the phone with
     * no download, else only the part of the web file it needs when the file allows, else the whole file) and a
     * `.obsi` file that opens the lesson there with this highlight. Core adds the highlight as text after these.
     */
    fun highlightOptions(app: ObsiLearnApp, id: String, h: Highlight): List<ExportOption> {
        val v = app.library.get(id) ?: return emptyList()
        val meta = v.meta
        val here = if (meta.isFile) app.courses.find(meta.parent) else app.courses.find(id)
        val course = here?.first
        val module = here?.second
        val lesson = if (meta.isFile) null else here?.third
        val title = meta.title.ifBlank { lesson?.title.orEmpty() }.ifBlank { "Lesson" }
        val placeName = if (meta.isFile) "" else ExportNames.clock(h.startSec)
        val name = listOf(title, placeName.replace(':', '.')).filter { it.isNotBlank() }.joinToString(" ")
        val out = ArrayList<ExportOption>()

        if (lesson != null && !h.picture && lesson.media.isNotBlank()) {
            val (from, to) = ExportParts.clipTimes(h.startSec, h.endSec, lesson.duration.takeIf { it > 0 } ?: meta.durationSec)
            val label = "Clip ${ExportNames.clock(from)} to ${ExportNames.clock(to)}"
            val words = h.text.trim().replace(Regex("\\s+"), " ")
            val about = "\u201C" + (if (words.length > 70) words.take(70).trimEnd() + "\u2026" else words) + "\u201D"
            val ext = ExportParts.mediaExt(lesson)
            val video = lesson.kind == "video" && ExportParts.isVideo(ext)
            val sid = course?.sourceId.orEmpty()
            val saved = offlineFile(app, id, "video") ?: offlineFile(app, id, "audio")
            val savedIsVideo = saved != null && offlineFile(app, id, "video") != null && video
            // MP4 family only: the phone cuts those without making them again.
            val cuttable = ExportParts.soundAsM4a(ext) || ext == "m4a"
            if (saved != null && (saved.extension.lowercase() in setOf("mp4", "m4a", "m4v", "mov", "3gp"))) {
                if (savedIsVideo) out += ExportOption.clip("hl-clip-mp4", "$label (MP4)", about, "mp4", from, to, input = { _, p -> p(1f); saved }, name = name, group = "Clip")
                out += ExportOption.clip("hl-clip-m4a", "$label (M4A)", about, "m4a", from, to, input = { _, p -> p(1f); saved }, name = name, group = "Clip")
            } else if (cuttable) {
                val web = webOf(app, sid, lesson.media)
                val key = Integer.toHexString(lesson.id.hashCode())
                val whole: suspend (Context, (Float) -> Unit) -> File = { ctx, p ->
                    val f = ExportSave.workFile(ctx, "hlclip-$key.$ext")
                    fetchToFile(app, sid, lesson.media, lesson.size, f, p)
                    ChunkDownload.discard(f)
                    f
                }
                // A web file is read for its index first: a fragmented MP4 then downloads only the clip's seconds.
                val streams = web?.let { (url, headers) -> listOf(RangeClip.Stream(ChunkDownload.Source(url, headers), key = "learn:${lesson.id}")) }.orEmpty()
                val size = lesson.size.takeIf { it > 0 }
                if (video) out += ExportOption.rangeClip("hl-clip-mp4", "$label (MP4)", about, "mp4", from, to, streams, whole, size, name = name, group = "Clip")
                out += ExportOption.rangeClip("hl-clip-m4a", "$label (M4A)", about, "m4a", from, to, streams, whole, size, name = name, group = "Clip")
            }
        }

        val publicMedia = lesson?.media?.takeIf {
            val kind = course?.let { c -> app.courses.source(c.sourceId)?.kind }
            (kind == "links" || kind == "feed") && (it.startsWith("http://", true) || it.startsWith("https://", true))
        }.orEmpty()
        val item = ExportParts.obsiItem(v, course?.title.orEmpty(), module?.title.orEmpty(), lesson?.kind.orEmpty(), publicMedia).copy(
            highlights = listOf(h),
            place = if (meta.isFile) ObsiFile.Place(word = h.startSec.toInt()) else ObsiFile.Place(sec = h.startSec),
        )
        out += HighlightExport.named(ExportOption.obsi(item), name)
        return out
    }

    // ------------------------------------------------------------------ a course

    /** Every row for a whole course or podcast show. Reads which lessons have transcripts: call off the main thread. */
    private fun courseOptions(app: ObsiLearnApp, courseId: String): Built {
        val course = app.courses.course(courseId) ?: return Built("", emptyList())
        val items = app.library.videos.value.associateBy { it.meta.id }
        val podcast = app.courses.source(course.sourceId)?.kind == "feed"
        val total = course.lessons.sumOf { l -> l.size + l.resources.sumOf { it.size } } + course.modules.sumOf { m -> m.resources.sumOf { it.size } }
        val anyMarks = items.values.any { v -> ExportParts.marks(v) > 0 && (course.lessons.any { it.id == v.meta.id || it.id == v.meta.parent }) }
        val anyNotes = anyMarks || course.lessons.any { app.library.hasTranscript(it.id) }
        val out = ArrayList<ExportOption>()
        out += ExportOption(
            "course-zip", if (podcast) "Every episode (zip)" else "Whole course (zip)",
            if (podcast) "Every episode with its notes and an index" else "Every lesson with its files, notes and an index",
            Icons.Rounded.FolderZip, "zip", size = ExportNames.size(total.takeIf { it > 0 })?.let { "about $it" }, name = course.title, group = "Course",
        ) { ctx, o, progress -> zipCourse(app, ctx, course, podcast, o, progress, only = null) }
        if (anyNotes) out += ExportOption(
            "notes-zip", "Notes for Obsidian (zip)", "One note per lesson with its transcript and highlights, captions and an index",
            Icons.AutoMirrored.Rounded.Notes, "zip", name = "${course.title} notes", group = "Course",
        ) { ctx, o, progress -> ExportZip.write(o, courseEntries(app, ctx, course, media = false), progress) }
        if (anyMarks) {
            val doc = ExportParts.courseDoc(course, items)
            if (doc.blocks.isNotEmpty()) out += ExportOption.document(doc.copy(title = "${course.title} highlights"), group = "Highlights", pictures = null)
            out += ExportOption.action(
                "obsidian", "Notes in Obsidian", "Saves each lesson's note with its highlights to ${app.notesFolder()}", Icons.Rounded.Diamond, group = "Obsi",
            ) { _ -> notesInObsidian(app, course) }
        }
        return Built(course.title, out)
    }

    /**
     * Writes the whole course zip, or with [only] just the lessons and files a last zip left out (their tags). A lesson
     * or file that cannot be fetched is left out and the rest is saved: the row then says "Saved 41 of 42 lessons. 1
     * could not be fetched." with a Retry that makes a zip of the missing ones. Fails when not one lesson came.
     */
    private suspend fun zipCourse(
        app: ObsiLearnApp, ctx: Context, course: Course, podcast: Boolean, out: OutputStream, progress: (Float) -> Unit, only: Set<String>?,
    ) {
        val entries = courseEntries(app, ctx, course, media = true, only = only)
        if (entries.isEmpty()) throw IOException("Nothing left to fetch. Every ${if (podcast) "episode" else "lesson"} is there.")
        val report = ExportZip.write(out, entries, progress)
        val lessons = entries.filter { it.tag.startsWith(ExportParts.LESSON_TAG) }.map { it.tag }.distinct()
        val missing = report.skippedTags
        val missingLessons = missing.count { it.startsWith(ExportParts.LESSON_TAG) }
        val missingFiles = missing.size - missingLessons
        if (lessons.isNotEmpty() && missingLessons == lessons.size) {
            throw IOException("Could not fetch any ${if (podcast) "episode" else "lesson"}. ${report.skipped.first().why}")
        }
        val note = ExportParts.partialNote(lessons.size, missingLessons, missingFiles, podcast) ?: return
        val again = missing.toSet()
        exportPartly(note, ExportOption(
            "course-zip-missing", if (podcast) "Missing episodes (zip)" else "Missing lessons (zip)", "Only what could not be fetched",
            Icons.Rounded.FolderZip, "zip", name = "${course.title} missing", group = "Course",
        ) { c, o, p -> zipCourse(app, c, course, podcast, o, p, only = again) })
    }

    /**
     * What goes in a course zip, `index.md` first: per lesson its video or audio ([media]), its note (transcript and
     * highlights), captions, the notes of its files' highlights and its files ([media]); then each module's loose
     * files ([media]). Without [media] it is the notes alone, for a vault.
     *
     * Everything fetched is optional: one lesson that fails is left out, not the whole zip. A lesson's media is tagged
     * [ExportParts.LESSON_TAG] and its id, a file [ExportParts.FILE_TAG] and its path. With [only] (such tags) the zip
     * holds just those, for a retry.
     */
    private suspend fun courseEntries(app: ObsiLearnApp, ctx: Context, course: Course, media: Boolean, only: Set<String>? = null): List<ExportZip.Entry> = withContext(Dispatchers.IO) {
        val items = app.library.loadedVideos().associateBy { it.meta.id }
        val fileItems = items.values.filter { it.meta.isFile && ExportParts.marks(it) > 0 }.groupBy { it.meta.parent }
        val paths = ExportParts.lessonPaths(course)
        val links = LinkedHashMap<String, MutableList<ExportParts.Link>>()
        val entries = ArrayList<ExportZip.Entry>()
        val sid = course.sourceId
        for (m in course.modules) {
            for (l in m.lessons) {
                val base = paths[l.id] ?: continue
                val list = links.getOrPut(l.id) { ArrayList() }
                val v = items[l.id]
                val lines = if (only != null) emptyList() else ExportParts.captionLines(app.library.loadTranscript(l.id)?.cues.orEmpty())
                fun wanted(tag: String) = only == null || tag in only
                if (only == null && v != null && (lines.isNotEmpty() || ExportParts.marks(v) > 0)) {
                    entries += ExportZip.Entry.text("$base.md", ExportParts.lessonDoc(v, course.title, m.title, l, lines, SpeakerNames.get(app).of(v.meta.id)).markdown())
                    list += ExportParts.Link("Notes", "$base.md")
                }
                if (media && l.media.isNotBlank() && wanted(ExportParts.LESSON_TAG + l.id)) {
                    val ext = ExportParts.mediaExt(l)
                    val path = "$base.$ext"
                    val whole = offlineFile(app, l.id, "video") ?: if (l.kind != "video") offlineFile(app, l.id, "audio") else null
                    entries += (if (whole != null) ExportZip.Entry.file(path, whole)
                    else ExportZip.Entry(path, l.size.takeIf { it > 0 } ?: -1) { o -> fetchTo(app, ctx, sid, l.media, l.size, "zip-" + Integer.toHexString(l.id.hashCode()), o) {} })
                        .optional(ExportParts.LESSON_TAG + l.id)
                    list += ExportParts.Link(if (l.kind == "video" && !ExportParts.isAudio(ext)) "Video" else "Audio", path)
                }
                if (lines.isNotEmpty()) {
                    entries += ExportZip.Entry.text("$base.srt", Captions.srt(lines))
                    list += ExportParts.Link("Captions", "$base.srt")
                } else if (media && l.subs.isNotBlank()) {
                    val path = "$base." + (ExportParts.extOf(l.subs) ?: "srt")
                    if (wanted(ExportParts.FILE_TAG + path)) {
                        entries += ExportZip.Entry(path) { o -> app.courses.open(sid, l.subs).use { copyStream(it, o, -1) {} } }.optional(ExportParts.FILE_TAG + path)
                        list += ExportParts.Link("Captions", path)
                    }
                }
                if (only == null) fileItems[l.id].orEmpty().forEach { f ->
                    val path = "$base - ${safe(f.meta.title)} highlights.md"
                    entries += ExportZip.Entry.text(path, ExportParts.lessonDoc(f, course.title, m.title, null, emptyList()).markdown())
                    list += ExportParts.Link("${f.meta.title} highlights", path)
                }
                if (media) {
                    val own = buildList {
                        if (l.page.isNotBlank()) add(Triple(l.page, "Page", "html"))
                        l.resources.forEach { add(Triple(it.uri, it.title, it.ext)) }
                    }
                    own.forEach { (uri, t, ext) ->
                        val path = "$base - ${safe(t.ifBlank { "File" })}" + if (ext.isBlank()) "" else ".$ext"
                        if (!wanted(ExportParts.FILE_TAG + path)) return@forEach
                        entries += ExportZip.Entry(path) { o -> withContext(Dispatchers.IO) { app.localFile(sid, uri) }.inputStream().use { copyStream(it, o, -1) {} } }
                            .optional(ExportParts.FILE_TAG + path)
                        list += ExportParts.Link(t.ifBlank { "File" }, path)
                    }
                }
            }
            if (media) {
                val folder = ExportParts.moduleFolder(course, m)
                m.resources.forEach { r ->
                    val path = folder + safe(r.title.ifBlank { "File" }) + if (r.ext.isBlank()) "" else ".${r.ext}"
                    if (only != null && ExportParts.FILE_TAG + path !in only) return@forEach
                    entries += ExportZip.Entry(path, r.size.takeIf { it > 0 } ?: -1) { o -> withContext(Dispatchers.IO) { app.localFile(sid, r.uri) }.inputStream().use { copyStream(it, o, -1) {} } }
                        .optional(ExportParts.FILE_TAG + path)
                }
            }
        }
        if (only != null) entries else listOf(ExportZip.Entry.text("index.md", ExportParts.indexMd(course, items, links))) + entries
    }

    // ------------------------------------------------------------------ Obsidian

    private suspend fun noteInObsidian(app: ObsiLearnApp, id: String): String {
        val said = AutoClip.run(app, id) ?: return "Nothing new to save."
        if (!AutoClip.worked(said)) throw IllegalStateException(said)
        return said
    }

    private suspend fun notesInObsidian(app: ObsiLearnApp, course: Course): String {
        val ids = course.lessons.map { it.id }.filter { ExportParts.marks(app.library.get(it)) > 0 }
        if (ids.isEmpty()) return "Nothing highlighted yet."
        var saved = 0
        var failed: String? = null
        for (id in ids) {
            val said = runCatching { AutoClip.run(app, id) }.getOrElse { e -> if (e is kotlinx.coroutines.CancellationException) throw e; e.message ?: "Not saved." }
            if (said == null) continue
            if (AutoClip.worked(said)) saved++ else if (failed == null) failed = said
        }
        if (saved == 0 && failed != null) throw IllegalStateException(failed)
        return when (saved) { 0 -> "Your notes are up to date."; 1 -> "Saved 1 note to Obsidian."; else -> "Saved $saved notes to Obsidian." }
    }

    // ------------------------------------------------------------------ fetching

    /** The copy kept on the phone in [mode] ("video" is the whole file, "audio" the sound), or null. */
    private fun offlineFile(app: ObsiLearnApp, id: String, mode: String): File? {
        if (app.offline.mode(id) != mode) return null
        val s = app.offline.localStreams(id) ?: return null
        return Uri.parse(s.audioUrl).path?.let { File(it) }?.takeIf { it.isFile && it.length() > 0 }
    }

    /** One line under a fetched file's row, saying where it comes from. */
    private fun aboutSource(source: Source?, uri: String): String = when {
        uri.startsWith("content:") || uri.startsWith("file:") || source?.kind == "folder" -> "The file as it is, from this phone"
        source?.kind == "feed" -> "Downloads it from the podcast"
        source?.kind == "links" -> "Downloads it from the web"
        source?.kind == "gdrive" -> "Fetches it from Google Drive"
        source != null && source.name.isNotBlank() -> "Fetches it from ${source.name}"
        else -> "Fetches it from where the course is"
    }

    /** The web address and headers of a file read over the web (a link, a podcast, WebDAV, the hub, a drive), or null. */
    private fun webOf(app: ObsiLearnApp, sourceId: String, uri: String): Pair<String, Map<String, String>>? {
        if (uri.startsWith("content:") || uri.startsWith("file:") || uri.startsWith("smb:", true)) return null
        val (url, headers) = app.courses.playable(sourceId, uri)
        return if (url.startsWith("http://", true) || url.startsWith("https://", true)) url to headers else null
    }

    /** The size of a file from its source, for the row: the phone's own record, or one byte asked of the server. */
    private suspend fun measure(app: ObsiLearnApp, sourceId: String, uri: String): Long? = withContext(Dispatchers.IO) {
        runCatching {
            if (uri.startsWith("content:")) {
                app.contentResolver.query(Uri.parse(uri), arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)
                    ?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }
            } else if (uri.startsWith("file:")) {
                Uri.parse(uri).path?.let { File(it).length() }?.takeIf { it > 0 }
            } else webOf(app, sourceId, uri)?.let { (url, headers) -> ExportPictures.length(ChunkDownload.client, ChunkDownload.Source(url, headers)) }
        }.getOrNull()?.takeIf { it > 0 }
    }

    /**
     * Writes a lesson file from its source into [out]: in ranged pieces for anything on the web (a stopped download
     * goes on from where it stopped on the next tap, by [key]), a plain read for the phone's folders and shares.
     */
    private suspend fun fetchTo(app: ObsiLearnApp, ctx: Context, sourceId: String, uri: String, size: Long, key: String, out: OutputStream, progress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            val web = webOf(app, sourceId, uri)
            if (web == null) {
                app.courses.open(sourceId, uri).use { copyStream(it, out, size, progress) }
                return@withContext
            }
            val tmp = ExportSave.workFile(ctx, "lesson-$key.${ExportParts.extOf(uri) ?: "bin"}")
            try {
                ChunkDownload.download(ChunkDownload.client, ChunkDownload.Source(web.first, web.second), tmp) { d, t -> if (t > 0) progress(d.toFloat() / t * 0.95f) }
                ExportOption.copy(tmp, out) { progress(0.95f + it * 0.05f) }
                ChunkDownload.discard(tmp)
            } finally {
                tmp.delete()
            }
        }

    /** Fetches a lesson file from its source into [dest], like [fetchTo]. */
    private suspend fun fetchToFile(app: ObsiLearnApp, sourceId: String, uri: String, size: Long, dest: File, progress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            val web = webOf(app, sourceId, uri)
            if (web != null) {
                ChunkDownload.download(ChunkDownload.client, ChunkDownload.Source(web.first, web.second), dest) { d, t -> if (t > 0) progress(d.toFloat() / t) }
                return@withContext
            }
            val part = File(dest.path + ".copy")
            try {
                app.courses.open(sourceId, uri).use { input -> part.outputStream().use { copyStream(input, it, size, progress) } }
                dest.delete()
                if (!part.renameTo(dest)) throw IOException("Could not keep the file.")
            } finally {
                part.delete()
            }
        }

    /** Copies [input] to [out], reporting 0 to 1 when [size] is known. Stops when the job is cancelled. */
    private suspend fun copyStream(input: InputStream, out: OutputStream, size: Long, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val buf = ByteArray(256 * 1024)
        var done = 0L
        var shown = 0f
        while (true) {
            ensureActive()
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            done += n
            if (size > 0) {
                val f = (done.toFloat() / size).coerceAtMost(1f)
                if (f - shown >= 0.01f) { shown = f; progress(f) }
            }
        }
        if (done == 0L) throw IOException("The file was empty.")
        progress(1f)
    }

    /** A name part with no folder marks in it, for a path in a zip. */
    private fun safe(s: String) = s.replace('/', '-').replace('\\', '-').trim()

    // ------------------------------------------------------------------ opening a .obsi file

    /**
     * Opens `.obsi` files meant for ObsiLearn: finds the lesson (by id, or by its title in a course of the same name),
     * or adds it from its web address when the file has one; adds the file's highlights, tags and transcript; and
     * opens it at the file's place. Call once from the app's onCreate.
     */
    fun install(app: ObsiLearnApp) {
        ObsiFile.onOpen { _, pack -> open(app, pack) }
    }

    private fun open(app: ObsiLearnApp, pack: ObsiFile.Pack): Boolean {
        val item = pack.item
        if (item.kind != "lesson" && item.kind != "file") return false
        val transcript = pack.assets[ExportParts.TRANSCRIPT_ASSET]?.let { f ->
            runCatching { json.decodeFromString(TranscriptData.serializer(), f.readText()) }.getOrNull()
        }
        app.appScope.launch {
            app.library.awaitLoaded()
            app.courses.awaitLoaded()
            var id: String? = if (item.kind == "file") item.id.takeIf { app.library.get(it) != null } else ExportParts.findLesson(app.courses.courses, item)
            // A file whose own item is not here: open its lesson, when that is here.
            if (id == null && item.kind == "file") {
                val parent = ExportParts.extra(item, "parent")
                id = parent.takeIf { p -> p.isNotBlank() && app.courses.find(p) != null }
            }
            // A pasted link or a podcast episode: anyone may fetch it, so it is added as a lesson.
            val media = ExportParts.extra(item, "media")
            if (id == null && media.isNotBlank()) id = runCatching { app.addLink(media) }.getOrNull()
            val lid: String = id ?: run {
                say(app, "This lesson is not on this phone. Add its course to ObsiLearn, then open the file again.")
                return@launch
            }
            // A lesson just added reaches the library a moment after its course is read.
            var waited = 0
            while (app.library.get(lid) == null && waited < 50) { delay(200); waited++ }
            if (app.library.get(lid) == null) { say(app, "Could not open this lesson."); return@launch }
            // A file's highlights belong to the file: opening its lesson instead leaves them out.
            val same = lid == item.id || item.kind == "lesson"
            val before = ExportParts.marks(app.library.get(lid))
            if (same) app.library.edit(lid) { ExportParts.withImported(it, item) }
            if (same && transcript != null && transcript.cues.isNotEmpty() && !app.library.hasTranscript(lid)) app.library.saveTranscript(lid, transcript)
            val added = ExportParts.marks(app.library.get(lid)) - before
            app.openItem.value = lid to (if (same) ExportParts.openAt(item) else -1.0)
            if (added > 0) say(app, if (added == 1) "Added 1 highlight." else "Added $added highlights.")
        }
        return true
    }

    private suspend fun say(app: ObsiLearnApp, text: String) = withContext(Dispatchers.Main) {
        Toast.makeText(app, text, Toast.LENGTH_LONG).show()
    }
}
