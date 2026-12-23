package app.obsilearn.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.obsilearn.data.CourseHighlights
import androidx.compose.runtime.remember
import app.obsi.core.data.Highlights
import app.obsi.core.data.TranscriptDoc
import app.obsi.core.data.Transcripts
import app.obsi.core.ui.HighlightSource
import app.obsi.core.ui.HighlightsLibrary

/**
 * Every highlight in one place. The page itself is shared by every Obsi app, in obsi-core.
 * With [courseId], only that course's highlights, lesson by lesson in the course's order.
 */
@Composable
fun HighlightsScreen(onBack: () -> Unit, courseId: String? = null) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val courses by app.courses.state.collectAsState()
    val course = remember(courses, courseId) { courseId?.let { id -> courses.courses.firstOrNull { it.id == id } } }
    // Each lesson's place in the course, for the order of the groups.
    val lessonOrder = remember(course) { course?.let { CourseHighlights.order(it.lessons.map { l -> l.id }) } }
    // Highlights from private courses stay in Settings › Private.
    val all = app.library.videos.collectAsState().value.shownLessons()
    // A course's lessons, and the files that sit with them, each with its place in the course.
    val places = remember(all, lessonOrder) {
        lessonOrder?.let { o -> all.mapNotNull { v -> CourseHighlights.placeOf(o, v.meta.id, v.meta.parent)?.let { v.meta.id to it } }.toMap() }
    }
    val items = remember(all, places) { if (places == null) all else all.filter { it.meta.id in places } }
    val sources = remember(items) { items.map { HighlightSource(it.meta.id, it.meta.title, it.meta.author, it.addedAt, it.highlights) } }
    HighlightsLibrary(
        onBack = onBack,
        videos = sources,
        place = { src, h -> app.placeOf(src.id, h.startSec) },
        onOpen = { id, h ->
            // A file keeps your place: the jump to the highlight is made by pendingSeek, so it is not moved here.
            if (app.library.get(id)?.meta?.isFile != true) app.library.edit(id) { it.copy(positionSec = h.startSec) }
            if (app.player.state.value.videoId == id) app.player.seekTo(h.startSec)
            app.pendingSeek.value = id to h.startSec
            nav.openVideo(id)
        },
        onRemove = { id, h -> app.library.edit(id) { v -> v.copy(highlights = v.highlights.filterNot { it.id == h.id }) } },
        onRestore = { id, h -> app.library.edit(id) { v -> v.copy(highlights = v.highlights + h) } },
        emptyHint = "Hold a word in a lesson or a file to highlight it. Everything you highlight or note shows up here.",
        canExport = true,
        // Each card's Save and share: a clip of that moment and a .obsi file that opens the lesson there.
        saveShare = { src, h -> LearnExport.highlightOptions(app, src.id, h) },
        // Memorize puts a highlight into Review; Edit note, Tags and Colour change it here and in its note.
        reviews = app.reviews,
        onEdit = { id, hid, change ->
            app.library.edit(id) { v -> v.copy(highlights = v.highlights.map { if (it.id == hid) change(it) else it }) }
        },
        title = course?.title ?: "Highlights",
        order = places?.let { o -> { id: String -> o[id] ?: Int.MAX_VALUE } },
        // The text laid out as the reader lays it out, so the highlight's words are found in it: the transcript
        // for a lesson, the file's text for a file.
        context = { src, h ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val v = items.firstOrNull { it.meta.id == src.id } ?: return@withContext null
                val doc = if (v.meta.isFile) app.fileDoc(v.meta) else app.library.loadTranscript(src.id)?.let { tr ->
                    TranscriptDoc.build(tr.cues, v.chapters, app.settings.state.value.lineLength, false)
                }
                doc?.let { Highlights.around(it, h) }
            }
        },
    )
}
