package app.obsilearn.ui

import app.obsi.core.ai.HighlightContext
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Hub
import app.obsi.core.ui.TagIdeasRow
import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import app.obsi.core.data.WATCH_LATER
import app.obsilearn.data.VideoMeta
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import app.obsi.core.ui.DrawerMenu
import app.obsi.core.ui.MenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.obsi.core.data.AppSettings
import app.obsi.core.data.Playlist
import app.obsilearn.data.SavedVideo
import app.obsi.core.obsidian.Sender
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import app.obsi.core.export.AnalyzeListRow
import app.obsi.core.export.rememberAnalyzeState

val LibrarySorts = listOf(
    "recent" to "Recent",
    "added" to "Date added",
    "title" to "Title",
    "author" to "Channel",
    "highlights" to "Most highlights",
)

fun List<SavedVideo>.sortedBy(sort: String, reversed: Boolean = false): List<SavedVideo> = when (sort) {
    "title" -> sortedBy { it.meta.title.lowercase() }
    "author" -> sortedWith(compareBy({ it.meta.author.lowercase() }, { it.meta.title.lowercase() }))
    "highlights" -> sortedByDescending { it.highlights.size }
    "added" -> sortedByDescending { it.addedAt }
    else -> this
}.let { if (reversed) it.reversed() else it }

val LibraryFilterSaver = androidx.compose.runtime.saveable.listSaver<LibraryFilter, String?>(
    { listOf(it.category, it.tag) }, { LibraryFilter(it[0], it[1]) },
)

/** A filter picked in the library: a category or a tag. */
data class LibraryFilter(val category: String? = null, val tag: String? = null) {
    fun matches(v: SavedVideo) = (category == null || v.category.equals(category, true)) && (tag == null || v.tags.any { it.equals(tag, true) })
    val active get() = category != null || tag != null
}

/** Sort button and the category and tag chips above the library. */
@Composable
fun LibraryControls(
    videos: List<SavedVideo>,
    sort: String,
    reversed: Boolean,
    onSort: (String) -> Unit,
    filter: LibraryFilter,
    onFilter: (LibraryFilter) -> Unit,
    hideDone: Boolean,
    onHideDone: (Boolean) -> Unit,
) {
    val categories = videos.map { it.category }.filter { it.isNotBlank() }.groupingBy { it.lowercase() }.eachCount()
    val names = videos.map { it.category }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.sortedByDescending { categories[it.lowercase()] ?: 0 }
    val tags = videos.flatMap { it.tags }.groupingBy { it.lowercase() }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    var menu by remember { mutableStateOf(false) }
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("sort") {
            androidx.compose.foundation.layout.Box {
                FilterChip(
                    selected = false, onClick = { menu = true },
                    label = { Text("Sort: " + (LibrarySorts.firstOrNull { it.first == sort }?.second ?: "Recent") + if (reversed) ", reversed" else "") },
                )
                DrawerMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    LibrarySorts.forEach { (id, label) ->
                        MenuItem(
                            text = { Text(label) }, onClick = { onSort(id); menu = false },
                            trailingIcon = { if (id == sort) Icon(if (reversed) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, "Tap to reverse", Modifier.size(18.dp)) },
                        )
                    }
                }
            }
        }
        // Only worth a chip once something is done.
        if (videos.any { it.done }) item("done") {
            FilterChip(selected = hideDone, onClick = { onHideDone(!hideDone) }, label = { Text("Hide done") })
        }
        if (filter.active) item("clear") {
            FilterChip(selected = true, onClick = { onFilter(LibraryFilter()) }, label = { Text("Clear filter") },
                trailingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(16.dp)) })
        }
        items(names, key = { "cat" + it.lowercase() }) { c ->
            FilterChip(
                selected = filter.category.equals(c, true),
                onClick = { onFilter(filter.copy(category = if (filter.category.equals(c, true)) null else c)) },
                label = { Text(c) },
            )
        }
        items(tags, key = { "tag$it" }) { t ->
            FilterChip(
                selected = filter.tag.equals(t, true),
                onClick = { onFilter(filter.copy(tag = if (filter.tag.equals(t, true)) null else t)) },
                label = { Text("#$t") },
            )
        }
    }
}

/** Everything you can do to one video, in one sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
/**
 * [pending] is a video that is not in the library yet, for example one from the feed. The sheet can
 * show it and act on it. It joins the library only when you choose something that needs it.
 */
fun VideoActionsSheet(
    videoId: String,
    inPlaylist: Boolean = false,
    pending: VideoMeta? = null,
    onDismiss: () -> Unit,
    /** A step to open at ("pick", "export", "analyze", "remove"), for a hold menu row that goes deeper. Back goes to the first page. */
    startStep: String? = null,
) {
    val app = LocalApp.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val videos by app.library.videos.collectAsState()
    val playlists by app.playlists.all.collectAsState()
    val saved by app.offline.saved.collectAsState()
    val progress by app.offline.progress.collectAsState()
    val failed by app.offline.failed.collectAsState()
    val queue by app.queue.ids.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val inLib = videos.any { it.meta.id == videoId }
    val v = videos.firstOrNull { it.meta.id == videoId }
        ?: pending?.takeIf { it.id == videoId }?.let { SavedVideo(meta = it) }
    if (v == null) { onDismiss(); return }
    val scope = rememberCoroutineScope()
    // Looking costs nothing. A choice that needs the video in the library puts it there first.
    fun act(block: () -> Unit) { if (inLib) block() else scope.launch { if (app.addToLibrary(videoId)) block() } }
    var step by remember(videoId) { mutableStateOf(startStep) }
    // A step opened from More goes back to More; one opened from the first page goes back there.
    var parent by remember(videoId) { mutableStateOf<String?>(null) }
    fun go(to: String) { parent = step; step = to }
    fun back() { step = if (step == "playlist") "pick" else if (step == "more") null else parent.takeIf { it != step } }

    val sheet = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = false)
    // A deeper step slides in inside this sheet, and gets the whole height.
    androidx.compose.runtime.LaunchedEffect(step) { if (step != null) runCatching { sheet.expand() } }
    SmoothSheet(onDismissRequest = onDismiss, sheetState = sheet) {
      SheetPages(step, onBack = { back() }, depth = { when (it) { null -> 0; "more" -> 1; "playlist" -> 3; else -> 2 } }) { page -> when (page) {
        null -> Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // header: what this video is
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    v.meta.thumb, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.width(104.dp).aspectRatio(16 / 9f).clip(RoundedCornerShape(16.dp)),
                )
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(v.meta.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(v.meta.author, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // What the row leaves out to stay short, as in ObsiRead: how often it was watched (read, for a file), and whether it went to the vault.
                    val also = RowLines.join(RowLines.times(if (v.meta.isFile) "Read" else "Watched", v.reads), "Clipped".takeIf { v.clippedAt > 0 })
                    if (also.isNotEmpty()) Text(also, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // quick actions
            val inQueue = videoId in queue
            // A file or a reading lesson is read, not played: open it, mark it done, or go to its lesson.
            val readOnly = v.meta.isFile || app.courses.find(videoId)?.third?.media?.isBlank() == true
            if (readOnly) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val nav = LocalNav.current
                ActionTile(Icons.Rounded.PlayArrow, "Open", false, Modifier.weight(1f)) {
                    onDismiss()
                    if (v.meta.isFile) openFile(ctx, app, v.meta.parent, v.meta.file, v.meta.title, v.meta.ext) else nav.openVideo(videoId)
                }
                ActionTile(Icons.Rounded.CheckCircle, if (v.done) "Done" else "Mark as done", v.done, Modifier.weight(1f)) {
                    app.setDone(videoId, !v.done)
                }
                if (v.meta.isFile && v.meta.parent.isNotBlank()) ActionTile(Icons.Rounded.School, "Lesson", false, Modifier.weight(1f)) {
                    onDismiss(); nav.openVideo(v.meta.parent)
                }
            } else Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Like a music app: Play next and Add to queue side by side, then the one save you use most.
                val tile = Modifier.weight(1f).fillMaxHeight()
                ActionTile(Icons.AutoMirrored.Rounded.PlaylistPlay, QueueWords.next, false, tile) { act { app.queue.playNext(videoId); onDismiss() } }
                if (inQueue) ActionTile(Icons.Rounded.Close, QueueWords.remove, true, tile) { app.queue.remove(videoId); onDismiss() }
                else ActionTile(Icons.Rounded.QueueMusic, QueueWords.add, false, tile) { act { app.queue.add(videoId); onDismiss() } }
                val later = playlists.firstOrNull { it.id == WATCH_LATER }?.videoIds?.contains(videoId) == true
                ActionTile(if (later) Icons.Rounded.CheckCircle else Icons.Rounded.WatchLater, if (later) "On the list" else "Watch later", later, tile) {
                    act {
                        if (later) app.playlists.removeVideo(WATCH_LATER, videoId)
                        else {
                            app.playlists.watchLater()
                            app.playlists.addVideo(WATCH_LATER, videoId)
                            android.widget.Toast.makeText(ctx, "Added to Watch later.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            // The few things done most. Everything else is one tap away under More, so this page reads at a glance.
            GroupCard {
                if (inLib) {
                    val inLists = playlists.filter { videoId in it.videoIds }
                    // Where it is goes under the name, whole, as Move to a folder does in ObsiRead.
                    ListRow(
                        "Add to a playlist", icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        subtitle = RowLines.filedIn(inLists.map { it.title }, "playlists", "Not in a playlist"),
                        onClick = { go("pick") },
                    )
                } else ListRow(Icons.Rounded.Add, "Add to library") { scope.launch { app.addToLibrary(videoId) } }
                RowDivider()
                ListRow(Icons.Rounded.CheckCircle, if (v.done) "Mark as not done" else "Mark as done", if (v.done) scheme.primary else scheme.onSurface) {
                    act { app.setDone(videoId, !v.done); onDismiss() }
                }
                RowDivider()
                if (v.meta.link.startsWith("http")) {
                    ListRow(Icons.Rounded.Share, "Share") {
                        runCatching {
                            ctx.startActivity(android.content.Intent.createChooser(
                                android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(android.content.Intent.EXTRA_SUBJECT, v.meta.title)
                                    .putExtra(android.content.Intent.EXTRA_TEXT, v.meta.link),
                                null,
                            ))
                        }
                        onDismiss()
                    }
                    RowDivider()
                }
                // Its video or sound, captions, transcript, highlights and the .obsi file, a step inside this sheet.
                ListRow(Icons.Rounded.IosShare, "Save and share…", subtitle = "Video, sound, transcript, notes and more") { go("export") }
                // With AI set up: Analyze, as in the reader's ⋮.
                val analyze = rememberAnalyzeState("learn:$videoId", v.meta.title.ifBlank { "Lesson" }, available = inLib)
                if (analyze != null) {
                    RowDivider()
                    AnalyzeListRow(analyze, "learn:$videoId") { go("analyze") }
                }
                RowDivider()
                ListRow(Icons.Rounded.MoreHoriz, "More") { go("more") }
            }
            if (inLib) GroupCard {
                ListRow(Icons.Rounded.Delete, "Remove from ObsiLearn", scheme.error) { go("remove") }
            }
        }
        // Everything else, in the same order in every Obsi app.
        "more" -> Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 8.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader("More", onBack = { step = null })
            val isSaved = videoId in saved
            val busy = progress[videoId]
            val nav = LocalNav.current
            GroupCard(Modifier.padding(start = 12.dp)) {
                val qAt = queue.indexOf(videoId)
                if (qAt >= 0 && qAt < queue.size - 1) {
                    ListRow(Icons.Rounded.ArrowDownward, "Move to end of queue") { app.queue.moveToEnd(videoId); onDismiss() }
                    RowDivider()
                }
                if (v.highlights.any { it.text.isNotBlank() } && HighlightContext.allowed(ctx)) {
                    val cr = contextRow(v.meta.id)
                    ListRow(
                        cr.label, cr.note.takeIf { !cr.enabled || cr.label != "Make context" }, cr.icon,
                        titleColor = if (cr.enabled) androidx.compose.ui.graphics.Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                        subtitleColor = if (cr.enabled) androidx.compose.ui.graphics.Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        onClick = if (cr.enabled) ({ HighlightContext.makeNow(ctx, v.meta.id); onDismiss() }) else null,
                    )
                    RowDivider()
                }
                // A row you can only fail with is not offered. It shows up once there is a note to open.
                if (videoNote(app, v) != null) {
                    ListRow(Icons.Rounded.Description, "Open note") { if (openVideoNote(ctx, app, v)) onDismiss() }
                    RowDivider()
                }
                // Everything AI made or found for this one, to see or undo. Only when there is something.
                rememberAiDidFor("learn:$videoId")?.let { did ->
                    ListRow(Icons.Rounded.AutoAwesome, "What AI did for this", subtitle = did) { AnalysisUi.openAiDid(ctx, "learn:$videoId"); onDismiss() }
                    RowDivider()
                }
                // Category and tags: all the typing lives here, never on the first page.
                if (inLib) {
                    ListRow(Icons.Rounded.Edit, "Edit details") { go("details") }
                    RowDivider()
                }
                // A copy to keep on this phone. A reading lesson has nothing to save. The row says how far it is.
                if (!v.meta.isFile && app.courses.find(videoId)?.third?.media?.isBlank() != true) {
                    when {
                        busy != null -> ListRow(if (busy < 0f) "Saving…" else "Saving, ${(busy * 100).toInt()}%", icon = Icons.Rounded.Download)
                        isSaved -> ListRow(Icons.Rounded.DownloadDone, "Remove offline copy", subtitle = "${"%.0f".format(app.offline.sizeMb(videoId))} MB on this phone") {
                            app.offline.remove(videoId)
                            android.widget.Toast.makeText(ctx, "Removed the offline copy.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        videoId in failed -> ListRow(Icons.Rounded.ErrorOutline, "Save offline again", subtitle = failed[videoId] ?: "The last try failed") { act { app.offline.saveAll(listOf(videoId), audioOnly = false) } }
                        else -> ListRow(Icons.Rounded.Download, "Save for offline") { act { app.offline.saveAll(listOf(videoId), audioOnly = false) } }
                    }
                    RowDivider()
                }
                ListRow(Icons.Rounded.Person, "Go to ${v.meta.author.ifBlank { "the course" }}") { nav.openCourseOf(videoId); onDismiss() }
                if (inLib) {
                    RowDivider()
                    ListRow(Icons.Rounded.PushPin, if (v.pinned) "Unpin" else "Pin to the top") { app.library.edit(videoId) { it.copy(pinned = !it.pinned) } }
                }
                if (inLib && inPlaylist) {
                    RowDivider()
                    ListRow(Icons.Rounded.Add, "Move to library") { app.library.edit(videoId) { it.copy(playlistId = "") }; onDismiss() }
                }
            }
        }
        "pick" -> Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(start = 8.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader("Add to a playlist", onBack = { back() })
            GroupCard(Modifier.padding(start = 12.dp)) {
                FieldBlock("Your playlists") {
                    // Type a few letters to find one, like Obsidian's quick switcher. What you type can be a new one.
                    var find by remember(videoId) { mutableStateOf("") }
                    val typed = find.trim()
                    // The lists it is in first, then the one you add to most, so the usual pick is the first chip.
                    val usual = remember(playlists) { Usual.guess(ctx, Usual.LIST, playlists.map { it.id }) }
                    val shownLists = if (typed.isEmpty()) playlists.sortedWith(compareByDescending<Playlist> { videoId in it.videoIds }.thenByDescending { it.id == usual }).take(8)
                    else playlists.mapNotNull { p -> Omni.fuzzy(p.title, typed)?.let { p to it.score } }.sortedByDescending { it.second }.map { it.first }.take(12)
                    if (playlists.isNotEmpty()) PillField(find, { find = it }, "Find or make a playlist", onDone = {
                        val hit = shownLists.firstOrNull()
                        if (hit != null) { app.playlists.addVideo(hit.id, videoId); Usual.used(ctx, Usual.LIST, hit.id) }
                        else if (typed.isNotEmpty()) app.playlists.create(typed).let { p -> app.playlists.addVideo(p.id, videoId); Usual.used(ctx, Usual.LIST, p.id) }
                        find = ""
                    })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        shownLists.forEach { p ->
                            val inIt = videoId in p.videoIds
                            FilterChip(
                                selected = inIt,
                                onClick = { if (inIt) app.playlists.removeVideo(p.id, videoId) else { app.playlists.addVideo(p.id, videoId); Usual.used(ctx, Usual.LIST, p.id) } },
                                label = { Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                        if (typed.isNotEmpty() && playlists.none { it.title.equals(typed, true) }) androidx.compose.material3.AssistChip(
                            onClick = { app.playlists.create(typed).let { p -> app.playlists.addVideo(p.id, videoId); Usual.used(ctx, Usual.LIST, p.id) }; find = "" },
                            label = { Text("New playlist \"$typed\"", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) },
                        ) else if (typed.isEmpty()) androidx.compose.material3.AssistChip(
                            onClick = { go("playlist") },
                            label = { Text("New playlist") },
                            leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) },
                        )
                    }
                }
            }
        }
        "details" -> Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(start = 8.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader("Edit details", onBack = { back() })
            CategoryTagsCard(v, videos)
        }
        "playlist" -> TextStep("New list", placeholder = "For example: Read this week", saveLabel = "Create", onBack = { back() }) { name ->
            val p = app.playlists.create(name)
            app.playlists.addVideo(p.id, videoId)
            Usual.used(ctx, Usual.LIST, p.id)
            back()
        }
        "export" -> LearnExport.LessonExportPanel(videoId, onBack = { back() })
        "analyze" -> LearnExport.LessonAnalyzePanel(videoId, onBack = { back() })
        "remove" -> ConfirmStep("Remove this lesson?", "Its highlights and saved audio are removed from this phone. Your Obsidian note stays.", "Remove", "Keep", onBack = { back() }) { app.removeVideo(videoId); onDismiss() }
        else -> androidx.compose.runtime.LaunchedEffect(page) { step = null }
      } }
    }

}

/** One question, asked the same way wherever a video can be removed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoveVideoDialog(onKeep: () -> Unit, onRemove: () -> Unit) {
    SmoothSheet(onDismissRequest = onKeep, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        ConfirmStep("Remove this lesson?", "Its highlights and saved audio are removed from this phone. Your Obsidian note stays.", "Remove", "Keep", onBack = onKeep, yes = onRemove)
    }
}

/**
 * What a hold on a library row opens: a menu growing out of the row ([LibraryHoldMenu]), in the same order as in
 * ObsiTube and ObsiRead. "Add to" the list you used last is one tap, with Undo ([notice]). A deeper row opens the
 * lesson's sheet at that step through [onSheet]; null opens its first page.
 */
@Composable
fun VideoHoldMenu(
    videoId: String,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
    onSheet: (String?) -> Unit,
    onToggleDone: (String) -> Unit,
    notice: (String, () -> Unit) -> Unit,
    /** Starts picking several, with this one picked: "Select several", last. Null where a list cannot pick. */
    onSelect: (() -> Unit)? = null,
) {
    val app = LocalApp.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val videos by app.library.videos.collectAsState()
    val playlists by app.playlists.all.collectAsState()
    val v = videos.firstOrNull { it.meta.id == videoId } ?: return
    // Folders are not lists you add to: with one folder and no playlist, the only choice would be the folder.
    val lastId = remember(expanded, playlists) { Usual.guess(ctx, Usual.LIST, playlists.filter { !it.folder }.map { it.id }) }
    val last = playlists.firstOrNull { it.id == lastId }?.takeIf { videoId !in it.videoIds }
    val analyze = rememberAnalyzeState("learn:$videoId", v.meta.title.ifBlank { "Lesson" })
    // A file or a reading lesson is read, not played.
    val readOnly = v.meta.isFile || app.courses.find(videoId)?.third?.media?.isBlank() == true
    LibraryHoldMenu(
        expanded, onDismiss,
        open = HoldItem(if (readOnly) "Open" else "Play", Icons.Rounded.PlayArrow) { onOpen(videoId) },
        playNext = if (readOnly) null else HoldItem(QueueWords.next, Icons.AutoMirrored.Rounded.PlaylistPlay) { app.queue.playNext(videoId) },
        addToLast = last?.let { p ->
            HoldItem("Add to ${p.title}", Icons.AutoMirrored.Rounded.PlaylistAdd) {
                app.playlists.addVideo(p.id, videoId)
                Usual.used(ctx, Usual.LIST, p.id)
                notice("Added to ${p.title}") { app.playlists.removeVideo(p.id, videoId) }
            }
        },
        addTo = HoldItem(if (last != null) "Add to another playlist…" else "Add to a playlist…", Icons.AutoMirrored.Rounded.PlaylistAdd) { onSheet("pick") },
        done = HoldItem(if (v.done) "Mark as not done" else "Mark as done", Icons.Rounded.CheckCircle) { onToggleDone(videoId) },
        analyze = analyze, analyzeKey = "learn:$videoId", onAnalyze = { onSheet("analyze") },
        saveShare = HoldItem("Save and share…", Icons.Rounded.IosShare) { onSheet("export") },
        more = HoldItem("More…", Icons.Rounded.MoreHoriz) { onSheet(null) },
        remove = HoldItem("Remove", Icons.Rounded.Delete, danger = true) { onSheet("remove") },
        onSelect = onSelect,
    )
}

/** Category and tags of one lesson, saved as you type. Lives in Edit details, so a hold menu never asks you to type. */
@Composable
private fun CategoryTagsCard(v: SavedVideo, videos: List<SavedVideo>) {
    val app = LocalApp.current
    val videoId = v.meta.id
    GroupCard(Modifier.padding(start = 12.dp)) {
        val everyCategory = remember(videos) { videos.map { it.category }.filter { it.isNotBlank() }.distinctBy { it.lowercase() } }
        var cat by remember(videoId) { mutableStateOf(v.category) }
        FieldBlock("Category") {
            PillField(cat, { cat = it; app.library.edit(videoId) { x -> x.copy(category = it.trim()) } }, "For example: Learning")
            val catSuggestions = suggestFor(everyCategory, cat)
            if (catSuggestions.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(catSuggestions, key = { "sc$it" }) { c ->
                        FilterChip(selected = false, onClick = { cat = c; app.library.edit(videoId) { x -> x.copy(category = c) } }, label = { Text(c) })
                    }
                }
            }
        }
        RowDivider(16.dp)

        var newTag by remember(videoId) { mutableStateOf("") }
        fun addTag(raw: String) {
            val t = raw.trim().removePrefix("#").replace(' ', '-')
            if (t.isNotEmpty()) app.library.edit(videoId) { x -> x.copy(tags = (x.tags + t).distinctBy { it.lowercase() }) }
            newTag = ""
        }
        FieldBlock("Tags") {
            if (v.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                v.tags.forEach { t ->
                    InputChip(
                        selected = true, onClick = { app.library.edit(videoId) { x -> x.copy(tags = x.tags - t) } },
                        label = { Text("#$t") }, trailingIcon = { Icon(Icons.Rounded.Close, "Remove $t", Modifier.size(16.dp)) },
                    )
                }
            }
            PillField(
                newTag, { newTag = it }, "Add a tag", onDone = { addTag(newTag) },
                trailing = { if (newTag.isNotBlank()) IconButton(onClick = { addTag(newTag) }) { Icon(Icons.Rounded.Add, "Add tag") } },
            )
            val everyTag = remember(videos) { videos.flatMap { it.tags }.distinctBy { it.lowercase() } }
            val tagSuggestions = suggestFor(everyTag.filter { t -> v.tags.none { it.equals(t, true) } }, newTag.removePrefix("#"))
            if (tagSuggestions.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tagSuggestions, key = { "st$it" }) { t ->
                        FilterChip(selected = false, onClick = { addTag(t) }, label = { Text("#$t") })
                    }
                }
            }
            // Auto (Settings › AI service): the ideas are added by themselves, with Undo.
            TagIdeasRow(
                v.meta.title, everyTag, v.tags, { addTag(it) },
                onAutoAdd = { more -> app.library.edit(videoId) { x -> x.copy(tags = (x.tags + more).distinctBy { it.lowercase() }) } },
                onUndo = { back -> app.library.edit(videoId) { x -> x.copy(tags = x.tags.filterNot { t -> back.any { it.equals(t, true) } }) } },
                // Tags added in the background (Settings › AI service) show here once, with Undo.
                itemId = videoId,
            )
        }
    }
}

@Composable
private fun RowDivider(start: androidx.compose.ui.unit.Dp = 50.dp) {
    androidx.compose.material3.HorizontalDivider(Modifier.padding(start = start), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

/** A titled block inside a [GroupCard]. */
@Composable
private fun FieldBlock(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** A slim one-line text field. The outlined field is 56dp tall, which is too big inside a panel. */
@Composable
internal fun PillField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.text.BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(44.dp).background(scheme.surfaceContainerHighest, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = scheme.outline)
                    inner()
                }
                trailing?.invoke()
            }
        },
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
}

/** One big, rounded button with an icon over a short label (up to two lines). Filled when it is switched on. */
@Composable
private fun ActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    busy: Float? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    androidx.compose.material3.Surface(
        onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ContextClick)
            onClick()
        },
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = if (active) scheme.primaryContainer else scheme.surfaceContainerHigh,
    ) {
        // A two-line label makes its row taller; every tile in the row fills that height and keeps its icon centred.
        Column(
            Modifier.fillMaxSize().padding(vertical = 14.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
            val tint = if (active) scheme.onPrimaryContainer else scheme.onSurface
            if (busy != null) {
                if (busy >= 0f) androidx.compose.material3.CircularProgressIndicator(progress = { busy }, modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                else androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
            } else Icon(icon, null, Modifier.size(24.dp), tint = tint)
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** The three-dot button that opens the sheet. */
@Composable
fun MoreButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.Rounded.MoreVert, "More", tint = MaterialTheme.colorScheme.outline) }
}

// ---------- playlists tab ----------

fun LazyListScope.playlistsTab(
    playlists: List<Playlist>,
    videos: List<SavedVideo>,
    openId: String?,
    onOpenPlaylist: (String?) -> Unit,
    onOpenVideo: (String) -> Unit,
    onMore: (String) -> Unit,
    /** False while searching: a playlist whose every lesson is done then ends with no "Next" row. */
    offerNext: Boolean = true,
) {
    val open = playlists.firstOrNull { it.id == openId }
    if (open == null) {
        if (playlists.isEmpty()) {
            item("pl-empty") {
                EmptyState(Icons.AutoMirrored.Rounded.PlaylistPlay, "No playlists yet", "Hold a lesson and tap Add to a playlist. Or tap New playlist.")
            }
        }
        items(playlists, key = { "pl" + it.id }) { p -> PlaylistRow(p, videos) { onOpenPlaylist(p.id) } }
        return
    }
    item("pl-head") { PlaylistHeader(open, onBack = { onOpenPlaylist(null) }) }
    val inList = open.videoIds.mapNotNull { id -> videos.firstOrNull { it.meta.id == id } }
    if (inList.isEmpty()) item("plv-empty") {
        EmptyState(Icons.AutoMirrored.Rounded.PlaylistPlay, "This playlist is empty", "Hold a lesson and tap Add to a playlist. Or pick several, then Add to a playlist.")
    }
    items(inList, key = { "plv" + it.meta.id }) { v -> QueueRow(v, onClick = { onOpenVideo(v.meta.id) }, onLongClick = { onMore(v.meta.id) }, trailing = { MoreButton { onMore(v.meta.id) } }) }
    // Every lesson done: one row at the foot opens the next playlist with something left. Never a dialog.
    if (offerNext && inList.isNotEmpty()) item("plv-finish") {
        val offer = remember(playlists, videos, open.id) {
            val kept = videos.associateBy { it.meta.id }
            ListFinish.offer(
                playlists.filter { !it.folder }.map { p -> ListFinish.Part(p.id, p.title, p.videoIds.filter { it in kept }) },
                open.id, { kept[it]?.done == true }, canArchive = false,
            )
        }
        if (offer is ListFinish.Offer.Next) FinishRow(offer, inList.size, onClick = { onOpenPlaylist(offer.id) })
    }
}

@Composable
private fun PlaylistRow(p: Playlist, videos: List<SavedVideo>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistThumb(p, videos, Modifier.width(116.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(p.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            // How far through it you are, not just how big it is.
            val done = remember(p.videoIds, videos) { val ids = p.videoIds.toHashSet(); videos.count { it.meta.id in ids && it.done } }
            Text(
                videoCount(p.videoIds.size) + if (done > 0) " · $done done" else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The first video's picture, even when that video is not in the library. An empty playlist gets a plain tile. */
@Composable
fun PlaylistThumb(p: Playlist, videos: List<SavedVideo>, modifier: Modifier = Modifier) {
    val thumb = p.videoIds.firstNotNullOfOrNull { id -> videos.firstOrNull { it.meta.id == id } }?.meta?.thumb
        ?: p.videoIds.firstOrNull()?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
    val shape = RoundedCornerShape(16.dp)
    if (thumb != null) AsyncImage(
        model = thumb, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = modifier.androidxAspect().clip(shape),
    ) else androidx.compose.foundation.layout.Box(
        modifier.androidxAspect().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.QueueMusic, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun Modifier.androidxAspect(): Modifier = this.aspectRatio(16 / 9f)

@Composable
private fun PlaylistHeader(p: Playlist, onBack: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val videos by app.library.videos.collectAsState()
    val progress by app.offline.progress.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    BackRow(p.title, onBack, videoCount(p.videoIds.size))
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { app.playlists.setRemoveWhenWatched(p.id, !p.removeWhenWatched) }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Remove lessons as I finish them", style = MaterialTheme.typography.bodyLarge)
                Text("When one plays to the end, it leaves this playlist.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.Switch(checked = p.removeWhenWatched, onCheckedChange = { app.playlists.setRemoveWhenWatched(p.id, it) })
        }
        PillButton("Play all", {
            val ids = p.videoIds.filter { app.library.get(it) != null }
            if (ids.isNotEmpty()) {
                // The rest of the playlist becomes the queue, in order. It is not an add, so no bar.
                app.queue.replace(ids.drop(1))
                val v = app.library.get(ids.first())!!
                app.player.load(v.meta.id, v.meta.title, v.meta.author, 0.0, force = true)
            }
        })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RowAction(QueueWords.next, { app.queue.playNext(p.videoIds) })
            RowAction(QueueWords.add, { app.queue.addToEnd(p.videoIds) })
            val busy = p.videoIds.count { it in progress }
            RowAction(if (busy > 0) "Saving…" else "Save offline", { app.offline.saveAll(p.videoIds, audioOnly = false) })
            RowAction("Delete playlist", { confirm = true })
        }
    }
    if (confirm) {
        SmoothSheet(onDismissRequest = { confirm = false }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            ConfirmStep("Delete this playlist?", "Lessons with highlights stay. The others are removed.", "Delete playlist", "Keep", onBack = { confirm = false }) {
                confirm = false
                p.videoIds.forEach { id ->
                    val v = videos.firstOrNull { it.meta.id == id } ?: return@forEach
                    if (v.playlistId == p.id) {
                        if (v.highlights.isNotEmpty() || v.clippedAt > 0) app.library.edit(id) { it.copy(playlistId = "") }
                        else app.removeVideo(id)
                    }
                }
                app.playlists.remove(p.id)
                onBack()
            }
        }
    }
}

// ---------- queue tab ----------

fun LazyListScope.queueTab(
    queue: List<String>, videos: List<SavedVideo>, nowId: String?, onOpenVideo: (String) -> Unit, onClear: () -> Unit, onRemove: (String) -> Unit, onMore: (String) -> Unit,
    /** Drag a row by its handle to a new place. Null (while searching the queue) leaves the handles out. */
    onMove: ((String, Int) -> Unit)? = null,
    /** Where an id is in the queue right now. */
    indexOf: (String) -> Int = { queue.indexOf(it) },
    /** With nothing in the queue: the lesson the course goes on to when this one ends (ObsiLearnApp.upcoming). */
    then: SavedVideo? = null,
) {
    val now = nowId?.let { id -> videos.firstOrNull { it.meta.id == id } }
    if (now != null) {
        item("q-now") { GroupLabel("Playing now", Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)) }
        item("q-now-row") { QueueRow(now, onClick = { onOpenVideo(now.meta.id) }, onLongClick = { onMore(now.meta.id) }) }
    }
    val rows = queue.mapNotNull { id -> videos.firstOrNull { it.meta.id == id } }
    // An empty queue is only its empty state, as in ObsiRead: an "Up next" label over nothing says nothing.
    if (rows.isNotEmpty() || now != null) item("q-label") {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // How many, and how long they play together (files have no time).
            val waiting = queue.mapNotNull { id -> videos.firstOrNull { it.meta.id == id } }
            val total = waiting.filter { !it.meta.isFile }.sumOf { (it.meta.durationSec.toDouble() - it.positionSec).coerceAtLeast(0.0) }
            GroupLabel(
                when {
                    waiting.isNotEmpty() -> listOfNotNull("Up next", "${waiting.size}", RowLines.length(total)).joinToString(" · ")
                    then != null -> "Up next · from the course"
                    else -> "Up next"
                },
                Modifier.weight(1f),
            )
            if (queue.isNotEmpty()) RowAction("Clear", onClear, Modifier.padding(end = 12.dp))
        }
    }
    // Nothing queued, but the course goes on by itself: say which lesson, so what plays next is never a surprise.
    if (rows.isEmpty() && then != null) {
        item("q-then") { QueueRow(then, onClick = { onOpenVideo(then.meta.id) }, onLongClick = { onMore(then.meta.id) }) }
    } else if (rows.isEmpty()) {
        item("q-empty") {
            EmptyState(androidx.compose.material.icons.Icons.Rounded.QueueMusic, "Nothing is waiting", "Hold a lesson, then tap Play next. When a lesson ends, the next one starts.")
        }
    }
    items(rows, key = { "q" + it.meta.id }) { v ->
        val still = reduceMotion()
        val remove: @Composable () -> Unit = {
            IconButton(onClick = { onRemove(v.meta.id) }) { Icon(Icons.Rounded.Close, "Remove from queue", tint = MaterialTheme.colorScheme.outline) }
        }
        if (onMove != null && rows.size > 1) QueueDragRow(
            v.meta.id, queue.size, indexOf, onMove,
            // The row under the finger follows it; only the others glide out of its way.
            placement = { dragging ->
                Modifier.animateItem(
                    fadeInSpec = null, fadeOutSpec = null,
                    placementSpec = if (dragging || still) null else androidx.compose.animation.core.spring(
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                        visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1),
                    ),
                )
            },
        ) { handle ->
            QueueRow(v, onClick = { onOpenVideo(v.meta.id) }, onLongClick = { onMore(v.meta.id) }, trailing = {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) { remove(); handle() }
            })
        }
        else androidx.compose.foundation.layout.Box(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) { QueueRow(v, onClick = { onOpenVideo(v.meta.id) }, onLongClick = { onMore(v.meta.id) }, trailing = remove) }
    }
}

@Composable
fun QueueRow(v: SavedVideo, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    val app = LocalApp.current
    Row(
        Modifier.fillMaxWidth().combinedClickable(onLongClick = onLongClick, onClick = onClick).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = v.meta.thumb, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.width(104.dp).androidxAspect().clip(RoundedCornerShape(Radius.thumb)),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(v.meta.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            // How long it plays (or how much is left), then who, so the queue's length reads at a glance.
            val time = if (v.done || v.meta.isFile) null else RowLines.left(v.positionSec, v.meta.durationSec.toDouble()) ?: RowLines.length(v.meta.durationSec.toDouble())
            Text(
                RowLines.join(time, v.meta.author.takeIf { it.isNotBlank() }),
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OfflineBadge(v.meta.id)
        }
        trailing()
    }
}

/** Used by the settings search and the home screen to describe the sort in words. */
fun AppSettings.sortLabel() = LibrarySorts.firstOrNull { it.first == librarySort }?.second ?: "Recent"

/** A small, plain mark on a video you finished. */
@Composable
fun DoneBadge() {
    val tone = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(14.dp), tint = tone)
        Text("Done", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium, color = tone)
    }
}

/** A small, plain line that says where a video's audio stands: on the phone, saving, or failed. */
@Composable
fun OfflineBadge(id: String) {
    val app = LocalApp.current
    val saved by app.offline.saved.collectAsState()
    val progress by app.offline.progress.collectAsState()
    val failed by app.offline.failed.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val busy = progress[id]
    val (icon, text, color) = when {
        busy != null -> Triple(Icons.Rounded.Download, if (busy < 0f) "Saving…" else "Saving ${(busy * 100).toInt()}%", scheme.primary)
        id in saved -> Triple(Icons.Rounded.DownloadDone, "Offline", scheme.onSurfaceVariant)
        id in failed -> Triple(Icons.Rounded.ErrorOutline, "Save failed", scheme.error)
        else -> return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, Modifier.size(14.dp), tint = color)
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/**
 * Opens the note for this video in Obsidian. Uses where the last clip went,
 * and falls back to finding the note by its source link in the vault index.
 * Returns false, after telling the user why, when there is nothing to open.
 */
private fun videoNote(application: app.obsilearn.ObsiLearnApp, v: SavedVideo): Pair<String, String>? {
    val s = application.settings.value
    val vault = v.noteVault.ifBlank { s.vault }
    if (v.notePath.isNotBlank() && vault.isNotBlank()) return vault to v.notePath
    val key = s.linkedVault(s.vault) ?: return null
    val ref = application.vaults.indexes.value[key]?.noteForSource(v.meta.url) ?: return null
    return key to ref.path
}

fun openVideoNote(ctx: android.content.Context, application: app.obsilearn.ObsiLearnApp, v: SavedVideo): Boolean {
    val found = videoNote(application, v)
    if (found == null) {
        android.widget.Toast.makeText(ctx, "No note yet. Save this lesson to Obsidian first.", android.widget.Toast.LENGTH_SHORT).show()
        return false
    }
    val (vault, path) = found
    val ok = Sender.openNote(ctx, vault, path)
    if (!ok) android.widget.Toast.makeText(ctx, "Obsidian is not installed.", android.widget.Toast.LENGTH_SHORT).show()
    return ok
}


/** Asks for a name, then makes the playlist. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewPlaylistDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    SmoothSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        TextStep("New playlist", placeholder = "For example: Watch this week", saveLabel = "Create", onBack = onDismiss) { name -> onCreate(name.trim()) }
    }
}
