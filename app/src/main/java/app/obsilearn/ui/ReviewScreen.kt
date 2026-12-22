package app.obsilearn.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.obsi.core.data.Highlight
import app.obsi.core.ui.HighlightReviewScreen
import app.obsi.core.ui.ReviewSessionState
import app.obsi.core.ui.rememberReviewSession

/** Review mode. The screen and its rules are shared by every Obsi app, in obsi-core. */
@Composable
fun ReviewScreen(onBack: () -> Unit, session: ReviewSessionState = rememberReviewSession()) {
    val app = LocalApp.current
    val nav = LocalNav.current
    // Highlights from private courses stay in Settings › Private.
    val items = app.library.videos.collectAsState().value.shownLessons()
    // Highlights deleted from Review, kept for Undo.
    val deleted = androidx.compose.runtime.remember { HashMap<String, Highlight>() }
    HighlightReviewScreen(
        onBack = onBack,
        reviews = app.reviews,
        items = items,
        itemId = { it.meta.id },
        itemTitle = { it.meta.title },
        place = { app.placeOf(it.item.meta.id, it.highlight.startSec) },
        onOpen = { e ->
            // A file keeps your place: the jump to the highlight is made by pendingSeek.
            if (app.library.get(e.itemId)?.meta?.isFile != true) app.library.edit(e.itemId) { it.copy(positionSec = e.highlight.startSec) }
            if (app.player.state.value.videoId == e.itemId) app.player.seekTo(e.highlight.startSec)
            app.pendingSeek.value = e.itemId to e.highlight.startSec
            nav.openVideo(e.itemId)
        },
        onEditNote = { e, text -> app.library.edit(e.itemId) { v -> v.copy(highlights = v.highlights.map { if (it.id == e.highlight.id) it.copy(note = text) else it }) } },
        onDelete = { e ->
            app.library.edit(e.itemId) { v ->
                v.highlights.firstOrNull { it.id == e.highlight.id }?.let { deleted[it.id] = it }
                v.copy(highlights = v.highlights.filterNot { it.id == e.highlight.id })
            }
        },
        // The highlight as it was stored (the card's copy has other dates), put back once.
        onRestore = { e ->
            val h = deleted.remove(e.highlight.id) ?: return@HighlightReviewScreen
            app.library.edit(e.itemId) { v -> if (v.highlights.any { it.id == h.id }) v else v.copy(highlights = v.highlights + h) }
        },
        state = session,
    )
}
