package app.obsilearn.ui

import app.obsi.core.ui.rememberSheetOrigin
import app.obsi.core.ui.sheetOrigin
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ContentCut
import app.obsilearn.data.PodcastSmarts
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.obsi.core.data.HttpWords
import app.obsi.core.ui.BackRow
import app.obsi.core.folder.FolderTree
import app.obsi.core.folder.FolderView
import app.obsi.core.ui.FolderHeader
import app.obsi.core.ui.FolderRow
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.MoreHoriz
import app.obsi.core.ui.CountBadge
import app.obsi.core.ui.GroupLabel
import app.obsi.core.ui.Radius
import app.obsilearn.data.SourceErrors
import app.obsilearn.ObsiLearnApp
import app.obsilearn.data.Course
import app.obsilearn.data.Lesson
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.Source
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A podcast: the course a feed makes, and its episodes newest first. */
class Show(val course: Course, val source: Source) {
    val episodes: List<Lesson> = course.lessons.sortedByDescending { it.published }
}

/** Every podcast you follow. A podcast is a feed source; the Courses tab leaves them out. */
fun podcastShows(app: ObsiLearnApp): List<Show> = app.courses.courses.mapNotNull { c ->
    app.courses.source(c.sourceId)?.takeIf { it.kind == "feed" }?.let { Show(c, it) }
}

/** True when the course comes from a podcast feed. */
fun isPodcast(app: ObsiLearnApp, c: Course) = app.courses.source(c.sourceId)?.kind == "feed"

/** Not played yet: not done, and stopped in the first seconds or not started. */
private fun fresh(id: String, byId: Map<String, SavedVideo>) = byId[id].let { it == null || (!it.done && it.positionSec < 5) }

/** New: not played, and out since you followed the show. The back catalogue of a show you just followed is not new. */
private fun isNew(e: Lesson, show: Show, byId: Map<String, SavedVideo>) =
    app.obsilearn.data.SourceRules.isNewEpisode(e.published, show.source.addedAt, fresh(e.id, byId))

/** How a show's episodes are listed: kept for each show, in ObsiLearn's settings. */
object PodcastView {
    fun oldestFirst(l: app.obsilearn.data.LearnSettings, showId: String) = l.podcastSort[showId] == "old"
    fun hidePlayed(l: app.obsilearn.data.LearnSettings, showId: String) = showId in l.podcastHidePlayed

    fun flipOrder(app: ObsiLearnApp, showId: String) = app.learn.update {
        it.copy(podcastSort = if (oldestFirst(it, showId)) it.podcastSort - showId else it.podcastSort + (showId to "old"))
    }

    fun flipPlayed(app: ObsiLearnApp, showId: String) = app.learn.update {
        it.copy(podcastHidePlayed = if (showId in it.podcastHidePlayed) it.podcastHidePlayed - showId else it.podcastHidePlayed + showId)
    }
}

/**
 * The Podcasts tab: new episodes from every show first, then the shows. A show opens to all its episodes.
 * An episode opens in the player with its transcript, to highlight what was said.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun LazyListScope.podcastsTab(
    shows: List<Show>,
    byId: Map<String, SavedVideo>,
    open: String?,
    onOpenShow: (String?) -> Unit,
    onPlay: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Show) -> Unit,
    /** Hold an episode: the same sheet as a lesson (played, offline, queue, playlists). */
    onMore: (String) -> Unit = {},
    /** Episodes marked played, all at once. */
    onMarkPlayed: (List<String>) -> Unit = {},
    /** Episodes to save for offline. */
    onSave: (List<String>) -> Unit = {},
    /** Look for new episodes now. */
    onCheck: () -> Unit = {},
    /** Source ids being read right now. */
    checking: Set<String> = emptySet(),
    /** ObsiLearn's settings now: how each show is sorted and filtered. */
    learn: app.obsilearn.data.LearnSettings = app.obsilearn.data.LearnSettings(),
    /** The folders of shows, the same folder system as every Obsi app, and the one you are in. */
    folders: FolderView? = null,
    folder: String = "",
    onFolder: (String) -> Unit = {},
    /** Hold a folder for its options; ask for a new folder in [folder]. */
    onFolderHold: (String) -> Unit = {},
    onNewFolder: (String) -> Unit = {},
    /** Hold a show: rename, move to a folder, offline, make private. */
    onShowHold: (String) -> Unit = {},
    /** A played episode swiped back to not played. */
    onUnplay: (String) -> Unit = {},
    /** An episode in the library swiped left: pin it to the top of Home, or unpin it. */
    onPin: ((String) -> Unit)? = null,
    /** Up next's Queue all: these episodes, in order, to the end of your queue. */
    onQueueAll: ((List<String>) -> Unit)? = null,
) {
    // Swipe an episode right for Played (or Not played), left for Pin (or Unpin) once it is in the library.
    // The hold sheet has both too, and Play next.
    val played: (Lesson) -> Unit = { e -> if (byId[e.id]?.done == true) onUnplay(e.id) else onMarkPlayed(listOf(e.id)) }
    if (shows.isEmpty() && folders?.paths.isNullOrEmpty()) {
        item("pod-empty") {
            app.obsi.core.ui.EmptyState(
                Icons.Rounded.Podcasts, "No podcasts yet",
                "Add a show by its name or feed address, then read along and highlight what was said.",
                action = "Add a podcast", onAction = onAdd,
            )
        }
        return
    }
    val show = shows.firstOrNull { it.course.id == open }
    if (show != null) {
        item("pod-show-head") {
            ShowHeader(
                show, byId, checking = show.source.id in checking, onBack = { onOpenShow(null) },
                onMarkPlayed = onMarkPlayed, onSave = onSave, onCheck = onCheck, onRemove = onRemove,
            )
        }
        item("pod-show-actions") {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val next = show.episodes.firstOrNull { fresh(it.id, byId) }
                if (next != null) app.obsi.core.ui.PillButton("Play newest", { onPlay(next.id) })
            }
        }
        val list = (if (PodcastView.oldestFirst(learn, show.course.id)) show.episodes.reversed() else show.episodes)
            .let { l -> if (PodcastView.hidePlayed(learn, show.course.id)) l.filter { byId[it.id]?.done != true } else l }
        if (list.isEmpty()) item("pe-none") {
            Text("Every episode is played.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(list, key = { "pe" + it.id }) { e -> EpisodeRow(e, show, byId[e.id], showName = false, onMore = { onMore(e.id) }, onPlayed = { played(e) }, onPin = pinFor(e.id, byId, onPin)) { onPlay(e.id) } }
        return
    }

    // Up next: what you started first, then new episodes, the shows you finish most first, taking turns so one
    // busy show does not bury the rest. See PodcastSmarts.smartOrder.
    val latest = smartUpNext(shows, byId, System.currentTimeMillis(), { s, e -> isNew(e, s, byId) })
    val here = folders?.spell(folder).orEmpty()
    if (latest.isNotEmpty() && here.isEmpty()) {
        item("pod-new-head") {
            val anyStarted = latest.any { (_, e) -> (byId[e.id]?.positionSec ?: 0.0) >= 5 }
            GroupLabel(
                if (anyStarted) "Up next" else "New episodes", Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                trailing = if (onQueueAll != null && latest.size > 1) "Queue all" else null,
                onTrailing = onQueueAll?.let { q -> { q(latest.map { it.second.id }) } },
            )
        }
        items(latest, key = { "pn" + it.second.id }) { (s, e) -> EpisodeRow(e, s, byId[e.id], showName = true, onMore = { onMore(e.id) }, onPlayed = { played(e) }, onPin = pinFor(e.id, byId, onPin)) { onPlay(e.id) } }
    }
    if (here.isNotEmpty() && folders != null) item("pod-folder-head") {
        FolderHeader(
            "Podcasts", here, folders.label(here, "podcast", "podcasts"), onBack = { onFolder(FolderTree.parent(here)) }, onGo = onFolder,
            trailing = { IconButton(onClick = { onFolderHold(here) }) { Icon(Icons.Rounded.MoreHoriz, "Folder options") } },
        )
    } else item("pod-shows-head") {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                GroupLabel(if (shows.any { it.source.id in checking }) "Shows \u00b7 looking for new episodes" else "Shows", trailing = "Add", onTrailing = onAdd)
            }
            if (folders != null) IconButton(onClick = { onNewFolder(here) }) { Icon(Icons.Rounded.CreateNewFolder, "New folder") }
        }
    }
    val byShow = shows.associateBy { it.course.id }
    val kids = folders?.children(here).orEmpty()
    items(kids, key = { "pf" + it.lowercase() }) { f ->
        FolderRow(
            FolderTree.name(f), folders!!.label(f, "podcast", "podcasts"),
            folders.coverIds(f).mapNotNull { id -> byShow[id]?.course?.cover?.takeIf { it.isNotBlank() } },
            onClick = { onFolder(f) }, onLongClick = { onFolderHold(f) },
            thumb = Modifier.size(56.dp),
        )
    }
    val inHere = if (folders == null) shows else folders.itemsIn(here).toHashSet().let { ids -> shows.filter { it.course.id in ids } }
    if (folders != null && here.isNotEmpty() && kids.isEmpty() && inHere.isEmpty()) item("pod-folder-empty") {
        app.obsi.core.ui.EmptyState(Icons.Rounded.Podcasts, "This folder is empty", "Hold a show and tap Move to a folder.")
    }
    items(inHere, key = { "ps" + it.course.id }) { s ->
        val new = s.episodes.count { isNew(it, s, byId) }
        Row(
            Modifier.fillMaxWidth()
                .combinedClickable(
                    onClick = { onOpenShow(s.course.id) },
                    onLongClick = { onShowHold(s.course.id) },
                )
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(s.course.cover, 56)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(s.course.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${s.episodes.size} episodes", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // New episodes are the one thing a show row needs you for: a count at the right.
            if (new > 0) CountBadge(new)
        }
    }
}

@Composable
private fun Cover(url: String, size: Int) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(Radius.thumb)).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        if (url.isNotBlank()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Rounded.Podcasts, null, tint = scheme.onSurfaceVariant)
    }
}

/** A show's top row: back, its name, and a menu with what you do to the whole show. */
@Composable
private fun ShowHeader(
    show: Show, byId: Map<String, SavedVideo>, checking: Boolean, onBack: () -> Unit,
    onMarkPlayed: (List<String>) -> Unit, onSave: (List<String>) -> Unit, onCheck: () -> Unit, onRemove: (Show) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var trimming by remember { mutableStateOf(false) }
    val unplayed = show.episodes.filter { byId[it.id]?.done != true }.map { it.id }
    val learnNow by LocalApp.current.learn.state.collectAsState()
    val trim = learnNow.podcastTrim[show.course.id]
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            // The trim shows only once it is set: "42 episodes · skips 0:30 and 15 s".
            val trimSaid = trim?.takeIf { !it.isOff }?.let { t ->
                " \u00b7 skips " + listOfNotNull(
                    t.intro.takeIf { it > 0 }?.let { PodcastSmarts.trimWords(it) + " intro" },
                    t.outro.takeIf { it > 0 }?.let { PodcastSmarts.trimWords(it) + " outro" },
                ).joinToString(" and ")
            }.orEmpty()
            BackRow(show.course.title, onBack, if (checking) "Looking for new episodes…" else "${show.episodes.size} episodes$trimSaid")
        }
        Box(Modifier.padding(end = 8.dp)) {
            val moreFrom = rememberSheetOrigin()
            IconButton(onClick = { menu = true }, modifier = Modifier.sheetOrigin(moreFrom)) { Icon(Icons.Rounded.MoreVert, "More") }
            app.obsi.core.ui.DrawerMenu(expanded = menu, onDismissRequest = { menu = false }) {
                val app = LocalApp.current
                val l by app.learn.state.collectAsState()
                val sid = show.course.id
                Item(if (PodcastView.oldestFirst(l, sid)) "Newest first" else "Oldest first", Icons.Rounded.SwapVert) { menu = false; PodcastView.flipOrder(app, sid) }
                Item(if (PodcastView.hidePlayed(l, sid)) "Show played" else "Hide played", Icons.Rounded.FilterList) { menu = false; PodcastView.flipPlayed(app, sid) }
                if (unplayed.isNotEmpty()) Item("Mark all played", Icons.Rounded.DoneAll) { menu = false; onMarkPlayed(unplayed) }
                if (unplayed.isNotEmpty()) Item("Save unplayed for offline", Icons.Rounded.Download) { menu = false; onSave(unplayed) }
                Item("Look for new episodes", Icons.Rounded.Refresh) { menu = false; onCheck() }
                Item("Skip intro and outro", Icons.Rounded.ContentCut) { menu = false; trimming = true }
                // Every episode in one zip, the notes for Obsidian, the highlights as one document.
                Item("Save and share…", Icons.Rounded.IosShare) { menu = false; LearnExport.course(sid, moreFrom) }
                Item("Unfollow", Icons.Rounded.DeleteOutline) { menu = false; asking = true }
            }
        }
    }
    if (trimming) TrimDialog(show.course) { trimming = false }
    if (asking) androidx.compose.material3.AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Unfollow ${show.course.title}?") },
        text = { Text("Its episodes leave ObsiLearn, and its note goes to the vault's trash, where you can get it back. Episodes with your highlights stay.") },
        confirmButton = { TextButton(onClick = { asking = false; onRemove(show) }) { Text("Unfollow") } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Keep") } },
    )
}

@Composable
private fun Item(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) =
    app.obsi.core.ui.MenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun EpisodeRow(
    e: Lesson, show: Show, v: SavedVideo?, showName: Boolean, onMore: () -> Unit = {},
    onPlayed: (() -> Unit)? = null, onPin: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val done = v?.done == true
    val total = (e.duration.takeIf { it > 0 } ?: v?.meta?.durationSec ?: 0).toDouble()
    val at = v?.positionSec ?: 0.0
    app.obsi.core.ui.SwipeRow(
        start = onPlayed?.let { go -> app.obsi.core.ui.SwipeAction(if (done) "Not played" else "Played", Icons.Rounded.CheckCircle, go) },
        end = onPin?.let { go ->
            val pinned = v?.pinned == true
            app.obsi.core.ui.SwipeAction(if (pinned) "Unpin" else "Pin", if (pinned) Icons.Outlined.PushPin else Icons.Rounded.PushPin, go)
        },
    ) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onLongClick = onMore, onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Cover(show.course.cover, 52)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                e.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (done) scheme.onSurfaceVariant else scheme.onSurface,
            )
            val bits = listOfNotNull(
                if (showName) show.course.title else null,
                e.published.takeIf { it > 0 }?.let { day(it) },
                when {
                    done -> "Played"
                    at > 5 && total > 0 -> minutes(total - at) + " left"
                    total > 0 -> minutes(total)
                    else -> null
                },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (done) { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(14.dp), tint = scheme.primary); Spacer(Modifier.width(4.dp)) }
                Text(bits.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (e.subs.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Subtitles, "Has a transcript", Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                }
            }
            if (!done && at > 5 && total > 0) LinearProgressIndicator(
                progress = { (at / total).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.padding(top = 6.dp).fillMaxWidth(0.6f).height(3.dp),
            )
            if (!showName && e.summary.isNotBlank()) Text(
                e.summary, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
    }
}

/** The left swipe of an episode: Pin, only for one that is in the library (it has a place to keep the pin). */
private fun pinFor(id: String, byId: Map<String, SavedVideo>, onPin: ((String) -> Unit)?): (() -> Unit)? =
    if (onPin == null || byId[id] == null) null else ({ onPin(id) })

private fun day(ms: Long): String {
    val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when {
        d == today -> "Today"
        d == today.minusDays(1) -> "Yesterday"
        d.year == today.year -> d.format(DateTimeFormatter.ofPattern("MMM d"))
        else -> d.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    }
}

private fun minutes(sec: Double): String {
    val m = (sec / 60).toInt().coerceAtLeast(1)
    return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
}

/** One show found by name, from Apple's public podcast list. */
private class Found(val name: String, val by: String, val art: String, val feed: String)

/** Shows whose name matches [term], from Apple's public podcast search. It needs no account or key. */
private fun searchShows(app: ObsiLearnApp, term: String): List<Found> {
    val url = android.net.Uri.parse("https://itunes.apple.com/search").buildUpon()
        .appendQueryParameter("media", "podcast").appendQueryParameter("entity", "podcast")
        .appendQueryParameter("limit", "25").appendQueryParameter("term", term).build().toString()
    val body = app.courses.http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
        if (!r.isSuccessful) error(HttpWords.say(r.code, "The podcast search"))
        r.body!!.string()
    }
    return Json.parseToJsonElement(body).jsonObject["results"]?.jsonArray.orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull.orEmpty()
        val feed = s("feedUrl")
        if (feed.isBlank()) null else Found(s("collectionName"), s("artistName"), s("artworkUrl100"), feed)
    }
}

/** Add a podcast: type its name to find it, or paste its feed address. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPodcastSheet(onDismiss: () -> Unit, onAdded: (String) -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var text by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    // Closed while a follow runs: the follow goes on, and how it went is said in a toast.
    val shown = remember { booleanArrayOf(true) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { shown[0] = false } }
    fun say(t: String) = android.widget.Toast.makeText(app, t, android.widget.Toast.LENGTH_LONG).show()
    val isAddress = text.trim().let { it.startsWith("http://", true) || it.startsWith("https://", true) }
    val results by produceState<Result<List<Found>>?>(null, text) {
        val t = text.trim()
        if (t.length < 2 || isAddress) { value = null; return@produceState }
        delay(400)
        value = withContext(Dispatchers.IO) { runCatching { searchShows(app, t) } }
    }

    fun add(name: String, feed: String) {
        if (adding != null) return
        adding = feed; problem = null
        val following = app.courses.state.value.sources.firstOrNull { it.kind == "feed" && it.uri.trim() == feed.trim() }
        if (following != null) { adding = null; onAdded(following.id); return }
        val s = Source("feed-" + System.currentTimeMillis().toString(36), "feed", name.ifBlank { feed }, feed.trim(), addedAt = System.currentTimeMillis())
        app.courses.addSource(s)
        // In the app's scope: closing the sheet must not stop the follow halfway.
        app.appScope.launch(Dispatchers.Main) {
            val r = runCatching { app.courses.scan(s.id) }
            adding = null
            if (r.isSuccess) { if (shown[0]) onAdded(s.id) else say("Following ${app.courses.courses.firstOrNull { it.sourceId == s.id }?.title ?: s.name}.") }
            else {
                app.courses.removeSource(s.id)
                val why = "Could not read that show's feed. " + SourceErrors.say(r.exceptionOrNull() ?: Exception(), s)
                if (shown[0]) problem = why else say(why)
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
            Text("Add a podcast", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                text, { text = it; problem = null },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                singleLine = true, shape = MaterialTheme.shapes.extraLarge,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (text.isNotEmpty()) IconButton(onClick = { text = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
                placeholder = { Text("Show name, or feed address") },
            )
            problem?.let { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = scheme.error, style = MaterialTheme.typography.bodySmall) }
            if (adding != null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp))
            when {
                isAddress -> FilledTonalButton(onClick = { add("", text.trim()) }, enabled = adding == null, modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text("Add this feed")
                }
                text.trim().length < 2 -> Text(
                    "Type a show's name to find it. Or paste the feed address from the show's website.",
                    Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
                results == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp))
                results!!.isFailure -> Text(
                    "Could not search. Check the internet, or paste the feed address.",
                    Modifier.padding(20.dp), color = scheme.onSurfaceVariant,
                )
                results!!.getOrThrow().isEmpty() -> Text("No show by that name. Try other words.", Modifier.padding(20.dp), color = scheme.onSurfaceVariant)
                else -> LazyColumn(Modifier.weight(1f)) {
                    items(results!!.getOrThrow(), key = { it.feed }) { f ->
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = adding == null) { add(f.name, f.feed) }.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Cover(f.art, 52)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(f.by, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (adding == f.feed) Text("Adding…", style = MaterialTheme.typography.labelMedium, color = scheme.primary)
                            else Icon(Icons.Rounded.Add, "Follow", tint = scheme.primary)
                        }
                    }
                }
            }
        }
    }
}
