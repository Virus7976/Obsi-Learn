package app.obsilearn.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.obsi.core.ui.HighlightReviewScreen

/** Review mode. The screen and its rules are shared by every Obsi app, in obsi-core. */
@Composable
fun ReviewScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    // Highlights from private courses stay in Settings › Private.
    val items = app.library.videos.collectAsState().value.shownLessons()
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
        onDelete = { e -> app.library.edit(e.itemId) { v -> v.copy(highlights = v.highlights.filterNot { it.id == e.highlight.id }) } },
    )
}
