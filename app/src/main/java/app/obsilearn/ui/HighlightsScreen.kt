package app.obsilearn.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.obsi.core.data.Highlights
import app.obsi.core.data.TranscriptDoc
import app.obsi.core.data.Transcripts
import app.obsi.core.ui.HighlightSource
import app.obsi.core.ui.HighlightsLibrary

/** Every highlight in one place. The page itself is shared by every Obsi app, in obsi-core. */
@Composable
fun HighlightsScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    // Highlights from private courses stay in Settings › Private.
    val items = app.library.videos.collectAsState().value.shownLessons()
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
