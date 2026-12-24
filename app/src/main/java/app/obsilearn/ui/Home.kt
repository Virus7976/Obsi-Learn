package app.obsilearn.ui

import app.obsi.core.export.AnalysesHomeRow
import app.obsi.core.ui.notPrivate
import app.obsilearn.data.SourceRules
import app.obsi.core.widget.WidgetActions

import app.obsi.core.speech.ReadAloud
import app.obsi.core.ui.rememberOtherHits
import app.obsi.core.ui.rememberOthersDue
import app.obsi.core.data.Transcripts

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.folder.FolderShelf
import app.obsi.core.folder.FolderTree
import app.obsi.core.lock.PrivateLock
import app.obsi.core.lock.PrivateMarks
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.obsi.core.data.Playlist
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.SourceErrors
import app.obsilearn.data.fraction
import app.obsilearn.data.contentKey
import app.obsilearn.data.VideoMeta
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    incoming: String?,
    onConsumed: () -> Unit,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.state.collectAsState()
    // Private courses, and their lessons, show only in Settings › Private.
    val videos = app.library.videos.collectAsState().value.shownLessons()
    // Only which video plays. The position changes five times a second and must not redraw this list.
    val nowId by remember { app.player.state.map { it.videoId }.distinctUntilChanged() }.collectAsState(app.player.state.value.videoId)

    var addOpen by remember { mutableStateOf(false) }
    /** The Add button, so the add sheet grows out of it. */
    val addOrigin = rememberSheetOrigin()
    var searchOpen by remember { mutableStateOf(false) }
    /** Words search opens with: the last search, after a hold on the search button. */
    var searchStart by remember { mutableStateOf("") }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var actionsMeta by remember { mutableStateOf<VideoMeta?>(null) }
    var newPlaylistOpen by remember { mutableStateOf(false) }
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var addInitial by remember { mutableStateOf<String?>(null) }
    val courseData by app.courses.state.collectAsState()
    // Podcasts have their own tab, so the Courses tab leaves them out.
    // What sits in a private folder shows only in Settings › Private too, and here while it is open.
    val privateMarks by PrivateMarks.inLists.collectAsState()
    val courseList = remember(courseData, privateMarks) { app.courses.courses.filter { !isPodcast(app, it) && !app.inPrivateFolder(it, privateMarks) } }.notPrivate("course") { it.id }
    val shows = remember(courseData, privateMarks) { podcastShows(app).filterNot { app.inPrivateFolder(it.course, privateMarks) } }.notPrivate("course") { it.course.id }
    // Podcasts sit in folders like courses do: the folder you are in, and the sheets it opens.
    val folderRecords by FolderShelf.all.collectAsState()
    val unlockedNow by PrivateLock.unlocked.collectAsState()
    val podcastFolders = remember(courseData, shows, folderRecords, privateMarks, unlockedNow) {
        app.folderView(true, courseData.courses, shows.map { it.course.id }, folderRecords, privateMarks, unlockedNow)
    }
    var podFolder by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var podFolderFor by remember { mutableStateOf<String?>(null) }
    var podNewFolderIn by remember { mutableStateOf<String?>(null) }
    var showFor by remember { mutableStateOf<String?>(null) }
    var openShow by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var addPodcastOpen by remember { mutableStateOf(false) }
    val byId = remember(videos) { videos.associateBy { it.meta.id } }
    val nav = LocalNav.current

    var tabRequest by remember { mutableStateOf<String?>(null) }
    // The new-episodes notification opens Podcasts, at its list of new episodes.
    val wantPodcasts by app.openPodcasts.collectAsState()
    LaunchedEffect(wantPodcasts) { if (wantPodcasts) { app.openPodcasts.value = false; openShow = null; tabRequest = "podcasts" } }
    var actionsFor by remember { mutableStateOf<String?>(null) }
    var actionsInPlaylist by remember { mutableStateOf(false) }
    var openPlaylist by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = LibraryFilterSaver) { mutableStateOf(LibraryFilter()) }
    val playlists by app.playlists.all.collectAsState()
    val queue by app.queue.ids.collectAsState()
    val reviewCards by app.reviews.cards.collectAsState()
    val othersDue = rememberOthersDue()
    val videoKey = remember(videos) { videos.contentKey() }
    val vocabWords by remember { Vocabulary.get(app) }.words.collectAsState()
    // The same count Review shows: highlights you picked to memorize, and saved words, within the daily limits.
    val dueCount = remember(videoKey, reviewCards, vocabWords, settings.reviewNewPerDay, settings.reviewMaxPerDay) {
        runCatching { app.reviews.todayCount(videos, vocabWords, settings.reviewNewPerDay, settings.reviewMaxPerDay) }.getOrDefault(0)
    } + othersDue

    LaunchedEffect(incoming) { if (incoming != null) onConsumed() }

    // The Continue widget's Add and Search buttons.
    val widgetAsk by WidgetActions.asked.collectAsState()
    LaunchedEffect(widgetAsk) {
        when (widgetAsk) {
            WidgetActions.ADD -> addOpen = true
            WidgetActions.SEARCH -> searchOpen = true
            else -> return@LaunchedEffect
        }
        WidgetActions.asked.value = null
    }

    // The Files tab took the place of Up next: a course has its own order, so a hand-made queue had little to do.
    val pickedTabs = settings.homeTabs.map { if (it == "queue") "files" else it }.distinct().filter { it in HomeTabs.keys }.ifEmpty { listOf("library") }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(pickedTabs.first()) }
    // The Queue tab, as in ObsiTube, comes by itself while a lesson waits or plays, and stays while you are on it.
    val waitingCount = remember(queue, videos) { queueWaiting(queue, videos) }
    val visibleTabs = if (waitingCount > 0 || nowId != null || tab == "queue") pickedTabs + "queue" else pickedTabs
    // With nothing queued, the lesson the course goes on to (Settings › Learning › Go on to the next lesson).
    val learnAuto by app.learn.state.collectAsState()
    val courseNext = remember(nowId, waitingCount, videos, learnAuto.autoNext) {
        val id = nowId
        if (id == null || waitingCount > 0) null else app.upcoming(id)?.id?.let { n -> videos.firstOrNull { it.meta.id == n } }
    }
    if (tab !in visibleTabs) tab = visibleTabs.first()
    tabRequest?.let { if (it in visibleTabs) tab = it; tabRequest = null }
    val showLibrary = tab == "library" || visibleTabs.size == 1
    val showFeed = false
    val showQueue = tab == "queue"
    val showFiles = tab == "files"
    val showPodcasts = tab == "podcasts"
    // New episodes are fetched when the tab opens, at most every ten minutes.
    LaunchedEffect(showPodcasts) { if (showPodcasts) app.refreshFeeds() }
    val scanningSources by app.courses.scanning.collectAsState()
    var fileKind by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("all") }
    // Kept like the courses' sort, so the Files tab opens sorted the way you left it.
    val learnNow by app.learn.state.collectAsState()
    val fileSort = learnNow.filesSort
    val courseState by app.courses.state.collectAsState()
    val savedOffline by app.offline.saved.collectAsState()
    val offlineFiles by app.offline.files.collectAsState()
    val allFiles = remember(courseState) { courseFiles(app.courses.courses) }.notPrivate("course") { it.course.id }
    // The courses page: its folders, sort, and the sheet of a course held down.
    val courseUi = rememberCourseListState(app, courseList, byId)
    OnChanged(tab) { query = ""; page = null }
    androidx.activity.compose.BackHandler(enabled = query.isNotEmpty() || page != null || openPlaylist != null || (showPodcasts && (openShow != null || podFolder.isNotEmpty())) || (showLibrary && courseUi.canGoBack)) {
        when {
            query.isNotEmpty() -> query = ""
            showPodcasts && openShow != null -> openShow = null
            showPodcasts && podFolder.isNotEmpty() -> podFolder = FolderTree.parent(podFolder)
            openPlaylist != null -> openPlaylist = null
            page != null -> page = null
            else -> courseUi.back()
        }
    }
    // Lessons of hidden courses stay out of Learning now. Worked out once per change, not per frame.
    val hiddenLessons = remember(courseState) { courseState.courses.filter { it.hidden }.flatMapTo(HashSet()) { c -> c.lessons.map { it.id } } }
    val libraryList = remember(videos) { videos.filter { it.playlistId.isEmpty() } }
    val resumeList = remember(libraryList, nowId, hiddenLessons) {
        libraryList.filter { !it.done && it.positionSec > 5 && it.resumeSec > 0.0 && it.meta.id != nowId && it.meta.id !in hiddenLessons }.sortedByDescending { maxOf(it.playedAt, it.updatedAt) }
    }
    val highlightCount = remember(videoKey) { videos.sumOf { v -> v.highlights.count { it.text.isNotBlank() || it.note.isNotBlank() } } }
    // A new search starts at the top, where the search box is, not wherever the list was scrolled to.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // Each tab, folder and See all page keeps its own place: going back to one finds it where you left it.
    val view = "$tab|${page.orEmpty()}|${openPlaylist.orEmpty()}|${if (showPodcasts) openShow.orEmpty() else ""}|${courseUi.folder}"
    val places = androidx.compose.runtime.saveable.rememberSaveable(saver = ScrollPlacesSaver) { HashMap<String, IntArray>() }
    var placeOf by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("$view#$query") }
    LaunchedEffect(view, query) {
        val now = "$view#$query"
        if (now != placeOf) {
            placeOf = now
            val at = if (query.isEmpty()) places[view] else null
            listState.scrollToItem(at?.getOrNull(0) ?: 0, at?.getOrNull(1) ?: 0)
        }
        if (query.isEmpty()) androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (i, o) -> places[view] = intArrayOf(i, o) }
    }
    var refreshing by remember { mutableStateOf(false) }
    val pullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    // A small "Added to queue" or "Playing next" with Undo, from anywhere on this screen.
    QueueAddedHost(app.queue, snackbar)
    // Every way of marking a video lands here, so each one can be undone the same way.
    fun toggleDone(id: String) {
        val was = videos.firstOrNull { it.meta.id == id }?.done ?: return
        app.setDone(id, !was)
        scope.undoNotice(snackbar, if (was) "Marked as not done" else "Marked as done") { app.setDone(id, was) }
    }
    // A hold on a library row: a menu out of that row (VideoHoldMenu). One row's menu at a time.
    var holdId by remember { mutableStateOf<String?>(null) }
    var holdOpen by remember { mutableStateOf(false) }
    var actionsStep by remember { mutableStateOf<String?>(null) }
    // The same lesson can be in two lists at once (Pick up and Pinned), so the key carries the list too.
    fun holdIn(list: String): (String) -> Unit = { holdId = list + ":" + it; holdOpen = true }
    val holdMenu: @Composable (String, String) -> Unit = { list, id ->
        if (holdId == list + ":" + id) VideoHoldMenu(
            id, holdOpen, onDismiss = { holdOpen = false }, onOpen = onOpen,
            onSheet = { step -> actionsInPlaylist = false; actionsStep = step; actionsFor = id },
            onToggleDone = { toggleDone(it) },
            notice = { said, undo -> scope.undoNotice(snackbar, said, undo) },
        )
    }
    // A swipe left on a library row pins it to the top of Home, or unpins it. Undo puts it back.
    fun togglePin(id: String) {
        val was = videos.firstOrNull { it.meta.id == id }?.pinned ?: return
        app.library.edit(id) { it.copy(pinned = !was) }
        scope.undoNotice(snackbar, if (was) "Unpinned" else "Pinned") { app.library.edit(id) { it.copy(pinned = was) } }
    }

    Box(Modifier.fillMaxSize()) {
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                settings.vaultFolders.keys.forEach { app.vaults.refresh(it, force = true) }
                app.updates.check()
                app.pullProgressNotes()
                scope.launch {
                    // A home server while you are away is left for later, not reported as a failure.
                    val net = runCatching { SourceErrors.network?.invoke() }.getOrNull()
                    val away = app.courses.state.value.sources.filterNot { SourceRules.reachable(it, net) }
                    val failed = app.courses.scanAll(skip = { s -> away.any { it.id == s.id } })
                    refreshing = false
                    (SourceErrors.refreshFailed(failed.map { (s, e) -> s.name to SourceErrors.say(e, s) })
                        ?: away.takeIf { it.isNotEmpty() }?.let { a -> "Not read: ${a.joinToString(", ") { it.name }}. They are read on their own Wi-Fi." })?.let {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(it, withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long)
                    }
                }
            },
            state = pullState,
            indicator = { PixelIndicator(pullState, refreshing, settings.pixelChar) },
        ) {
        // Changing tab: the new page fades in and slides a little from the side of the tab you came from.
        val tabIndex = visibleTabs.indexOf(tab).coerceAtLeast(0)
        // The new page starts hidden in the very frame the tab changes, so the old value never flashes it in.
        val lastTab = remember { intArrayOf(tabIndex) }
        val tabWay = remember(tabIndex) { if (tabIndex >= lastTab[0]) 1 else -1 }
        val tabIn = remember(tabIndex) { androidx.compose.animation.core.Animatable(if (tabIndex == lastTab[0]) 1f else 0f) }
        LaunchedEffect(tabIndex) {
            lastTab[0] = tabIndex
            tabIn.animateTo(1f, androidx.compose.animation.core.tween(280, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.9f, 0.1f, 1f)))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                alpha = tabIn.value
                translationX = (1f - tabIn.value) * tabWay * 28.dp.toPx()
            },
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 8.dp,
                bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + if (visibleTabs.size > 1) 160.dp else if (nowId != null) 140.dp else 100.dp,
            ),
        ) {
            // The page's name, large, like a title in Apple's apps. The tabs that change it are at the bottom.
            item("head") {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (visibleTabs.size > 1) tabName(tab.takeIf { it in visibleTabs } ?: visibleTabs.first()) else "ObsiLearn",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                        maxLines = 1,
                    )
                    // Small round buttons, like Apple's. Search sits by the tabs when there are tabs.
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(end = 12.dp)) {
                        Box(Modifier.sheetOrigin(addOrigin)) { RoundButton(Icons.Rounded.Add, "Add a course") { addOpen = true } }
                        if (visibleTabs.size <= 1) RoundButton(Icons.Rounded.Search, "Search everything", onLongClick = { searchStart = settings.recentSearches.firstOrNull().orEmpty(); searchOpen = true }, onLongClickLabel = "Search again") { searchStart = ""; searchOpen = true }
                        // A ring while an update downloads, a dot when one is out or ready to install. Otherwise a ring
                        // while a long job runs, like linking past items: the update ring wins. The update sheet grows out of it.
                        val mark = rememberUpdateMark()
                        val jobsMark = rememberJobsMark()
                        val jobRing = !mark.ring && jobsMark.ring
                        Box(Modifier.sheetOrigin(UpdateSheetOrigin)) {
                            RoundButton(
                                Icons.Rounded.Settings, if (jobRing) "Settings. ${jobsMark.said}" else "Settings",
                                progress = if (jobRing) jobsMark.progress else mark.progress, ring = mark.ring || jobsMark.ring,
                                badge = mark.badge, onClick = onSettings,
                            )
                        }
                    }
                }
            }

            val libraryVideos = libraryList
            val inPlaylist = showLibrary && openPlaylist != null && playlists.any { it.id == openPlaylist }
            val searching = query.isNotBlank()
            val browsing = showLibrary && !inPlaylist && !searching && page == null
            // What is playing now is in the bar at the bottom already.
            val resumeAll = resumeList
            val pinned = libraryVideos.filter { it.pinned }
            val onMoreVideo: (String) -> Unit = { actionsInPlaylist = false; actionsFor = it }
            val rowPad = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp)

            // First the thing you most likely came back for. One list, one shape: three rows you can scan, and the rest behind See all.
            if (browsing && resumeAll.isNotEmpty()) {
                item("resume-label") { SectionHeader("Learning now", resumeAll.size, limit = 3) { page = "resume" } }
                items(resumeAll.take(3), key = { "r" + it.meta.id }) { v ->
                    androidx.compose.foundation.layout.Box(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) { SwipeDone(v.done, { toggleDone(v.meta.id) }, pinned = v.pinned, onPin = { togglePin(v.meta.id) }) { ContinueRow(v, onMoreVideo, ::toggleDone, onHold = holdIn("r")) { onOpen(v.meta.id) } }; holdMenu("r", v.meta.id) }
                }
            }

            // The search icon covers everything you saved. A box here is only for a long list of this one kind.
            val listSize = when {
                showQueue -> queue.size
                showFiles -> allFiles.size
                inPlaylist -> playlists.firstOrNull { it.id == openPlaylist }?.videoIds?.size ?: 0
                page == "playlists" -> playlists.size
                page == "resume" -> resumeAll.size
                page == "pinned" -> pinned.size
                showLibrary && !inPlaylist && page == null -> courseList.size
                else -> 0
            }
            if (listSize >= 8 || query.isNotEmpty()) item("search") {
                SearchField(
                    query, { query = it },
                    when {
                        showQueue -> "Search the queue"
                        showFiles -> "Search the files"
                        openPlaylist != null -> "Search this playlist"
                        else -> "Search this list"
                    },
                )
            }

            if (showFiles) filesTab(
                files = if (query.isBlank()) allFiles else allFiles.filter { matchesQuery(query, it.title, it.lessonTitle, it.course.title) },
                items = byId, fileId = app::fileId, offline = { f -> app.offline.fileSaved(f.lessonId, f.uri, offlineFiles) },
                kind = fileKind, onKind = { fileKind = it }, sort = fileSort, onSort = { v -> app.learn.update { it.copy(filesSort = v) } },
                onOpen = { f -> openFile(ctx, app, f.lessonId, f.uri, f.title, f.ext) },
                // Hold a file for the same sheet as a lesson: done, tags, playlists, context, its note.
                onMore = { f -> app.fileItem(f.lessonId, f.uri, f.title, f.ext)?.let { actionsInPlaylist = false; actionsFor = it } },
            )

            if (showPodcasts) podcastsTab(
                shows = shows, byId = byId, open = openShow, onOpenShow = { openShow = it }, onPlay = onOpen,
                onAdd = { addPodcastOpen = true },
                onRemove = { s -> openShow = null; app.courses.removeSource(s.source.id) },
                onMore = { id -> actionsInPlaylist = false; actionsFor = id },
                onMarkPlayed = { ids ->
                    app.setDone(ids, true)
                    scope.undoNotice(snackbar, if (ids.size == 1) "Marked 1 as played" else "Marked ${ids.size} as played") { app.setDone(ids, false) }
                },
                onSave = { ids -> app.offline.saveAll(ids, audioOnly = false) },
                onCheck = { app.refreshFeeds(force = true) },
                checking = scanningSources,
                learn = learnNow,
                folders = podcastFolders, folder = podFolder, onFolder = { podFolder = it },
                onFolderHold = { podFolderFor = it }, onNewFolder = { podNewFolderIn = it }, onShowHold = { showFor = it },
                onUnplay = ::toggleDone, onPin = ::togglePin,
                // The queue says "Added 6 to queue" with Undo by itself.
                onQueueAll = { ids -> ids.filter { it !in queue }.takeIf { it.isNotEmpty() }?.let { app.queue.addToEnd(it) } },
            )

            if (showQueue) queueTab(
                queue = if (query.isBlank()) queue else videos.associateBy { it.meta.id }.let { byId -> queue.filter { id -> byId[id]?.matchesQuery(query) == true } },
                videos = videos, nowId = if (query.isBlank()) nowId else null, onOpenVideo = onOpen,
                // Clear and Remove say what they did, with Undo that puts the queue back as it was.
                onClear = {
                    val was = app.queue.ids.value
                    app.queue.clear()
                    if (was.isNotEmpty()) scope.undoNotice(snackbar, if (was.size == 1) "Queue cleared" else "Cleared ${was.size} from the queue") { app.queue.replace(was) }
                },
                onRemove = { id ->
                    val was = app.queue.ids.value
                    app.queue.remove(id)
                    scope.undoNotice(snackbar, "Removed from queue") { app.queue.replace(was) }
                },
                onMore = { actionsInPlaylist = false; actionsFor = it },
                // Drag by the handle to reorder; not while the queue is filtered by a search.
                onMove = if (query.isBlank()) ({ id, to -> app.queue.move(id, to) }) else null,
                indexOf = { app.queue.ids.value.indexOf(it) },
                then = if (query.isBlank()) courseNext else null,
            )

            if (inPlaylist) playlistsTab(
                playlists = playlists, videos = if (query.isBlank()) videos else videos.filter { it.matchesQuery(query) }, openId = openPlaylist,
                onOpenPlaylist = { openPlaylist = it }, onOpenVideo = onOpen,
                onMore = { actionsInPlaylist = true; actionsFor = it },
                offerNext = query.isBlank(),
            )
            // The card above already shows this video, so it is not repeated here.
            val pinnedRow = pinned.filter { it.meta.id != resumeAll.firstOrNull()?.meta?.id }
            if (browsing && pinnedRow.isNotEmpty()) {
                item("pinned-label") { SectionHeader("Pinned", pinned.size, limit = 3) { page = "pinned" } }
                items(pinnedRow.take(3), key = { "pn" + it.meta.id }) { v -> androidx.compose.foundation.layout.Box { SwipeDone(v.done, { toggleDone(v.meta.id) }, pinned = v.pinned, onPin = { togglePin(v.meta.id) }) { VideoRow(v, onMoreVideo, onHold = holdIn("pn")) { onOpen(v.meta.id) } }; holdMenu("pn", v.meta.id) } }
            }
            if (browsing && playlists.isNotEmpty()) {
                item("pl-label") { SectionHeader("Playlists", playlists.size, limit = 3) { page = "playlists" } }
                items(playlists.take(3), key = { "pc" + it.id }) { p -> PlaylistLine(p, videos) { openPlaylist = p.id } }
            }
            if (showLibrary && !inPlaylist && page != null) {
                val pageTitle = when (page) { "playlists" -> "Playlists"; "resume" -> "Learning now"; else -> "Pinned" }
                val pageCount = when (page) { "playlists" -> playlists.size; "resume" -> resumeAll.size; else -> pinned.size }
                item("page-head") { BackRow(pageTitle, { page = null }, "$pageCount") }
                if (page == "playlists") {
                    item("pl-new") {
                        TextButton(onClick = { newPlaylistOpen = true }, modifier = Modifier.padding(horizontal = 10.dp)) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New playlist")
                        }
                    }
                    playlistsTab(
                        playlists = playlists.filter { matchesQuery(query, it.title) }, videos = videos, openId = null,
                        onOpenPlaylist = { openPlaylist = it }, onOpenVideo = onOpen, onMore = { actionsInPlaylist = true; actionsFor = it },
                    )
                } else {
                    val list = (if (page == "pinned") pinned else resumeAll).filter { it.matchesQuery(query) }
                    if (list.isEmpty()) item("page-none") { Text("Nothing here matches.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(list, key = { "pg" + it.meta.id }) { v -> androidx.compose.foundation.layout.Box { SwipeDone(v.done, { toggleDone(v.meta.id) }, pinned = v.pinned, onPin = { togglePin(v.meta.id) }) { VideoRow(v, onMoreVideo, onHold = holdIn("pg")) { onOpen(v.meta.id) } }; holdMenu("pg", v.meta.id) } }
                }
            }

            if (showLibrary && !inPlaylist && page == null) {
                coursesSection(app, courseUi, query, onOpenCourse = nav.openCourse, onPlay = onOpen, onAdd = { addOpen = true }, onManage = nav.openLearnSettings)
            }

            // More: what you saved and how your week went. Review has its own place, so it is not repeated.
            val savedCount = videos.sumOf { v -> v.highlights.count { it.text.isNotBlank() || it.note.isNotBlank() } }
            if (browsing) item("more") {
                Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 16.dp)) {
                    Text("More", Modifier.padding(start = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (savedCount > 0) ListRow("Highlights", icon = Icons.Rounded.BorderColor, value = glanceCount(savedCount), onClick = nav.openHighlights)
                    // What AI made (deep analyses), next to what you highlighted. Only once there is one.
                    AnalysesHomeRow()
                    // With a daily goal, a ring on this row fills as you learn; hold it for your streak.
                    GoalStatsRow(nav.openStats)
                }
            }
        }
        }

        if (addPodcastOpen) AddPodcastSheet(
            onDismiss = { addPodcastOpen = false },
            onAdded = { id -> addPodcastOpen = false; openShow = app.courses.courses.firstOrNull { it.sourceId == id }?.id },
        )
        if (newPlaylistOpen) NewPlaylistDialog(
            onDismiss = { newPlaylistOpen = false },
            onCreate = { name -> app.playlists.create(name); newPlaylistOpen = false },
        )

        if (searchOpen) LibrarySearchSheet(
            startWith = searchStart,
            onDismiss = { searchOpen = false; searchStart = "" },
            onOpenPlaylist = { id -> query = ""; page = null; tab = "library"; openPlaylist = id },
        )

        if (addOpen) androidx.compose.runtime.CompositionLocalProvider(LocalSheetOrigin provides addOrigin) { AddSourceSheet(onDismiss = { addOpen = false }) }

        CourseListSheets(courseUi)
        // A show's sheet and the podcast folders' sheets: the same ones courses have.
        showFor?.let { id -> CourseSheet(id, onDismiss = { showFor = null }, onNotice = { t, undo -> if (undo != null) CourseNotice.post(t, undo) }) }
        podFolderFor?.let { path ->
            FolderOptionsSheet(
                space = app.podcastFolders, view = podcastFolders, path = path, onDismiss = { podFolderFor = null },
                onOpen = if (FolderTree.same(podFolder, path)) null else ({ openShow = null; podFolder = path }),
                onNewInside = { podNewFolderIn = path },
                onMoved = { from, to -> FolderTree.moved(podFolder, from, to)?.let { podFolder = it } },
                onDeleted = { name, undo ->
                    FolderTree.moved(podFolder, path, FolderTree.parent(path))?.let { podFolder = it }
                    CourseNotice.post("Deleted $name", undo)
                },
            )
        }
        podNewFolderIn?.let { inside ->
            NewFolderSheet(inside, onDismiss = { podNewFolderIn = null }) { name ->
                if (app.podcastFolders.create(inside, name).isNotEmpty()) podFolder = inside
            }
        }
        // The folder you were in is gone (deleted, made private, or moved on another phone): up to one still there.
        LaunchedEffect(podcastFolders, podFolder) {
            while (podFolder.isNotEmpty() && !podcastFolders.has(podFolder)) podFolder = FolderTree.parent(podFolder)
        }
        // A course hidden, moved, renamed or marked from its sheet or its page: one line here, with Undo.
        LaunchedEffect(Unit) {
            CourseNotice.pending.collect { n ->
                if (n == null) return@collect
                CourseNotice.pending.value = null
                scope.undoNotice(snackbar, n.first, n.second)
            }
        }
        actionsFor?.let { id -> VideoActionsSheet(id, inPlaylist = actionsInPlaylist, pending = actionsMeta, onDismiss = { actionsFor = null; actionsStep = null }, startStep = actionsStep) }

        StatusBarScrim()
        // The mini player rests on the tab bar, like Apple Music: what plays, then where you can go.
        val tabbed = visibleTabs.size > 1
        val still = reduceMotion()
        HomeDock(
            listen = remember { ReadAloud.get(ctx) },
            onSearch = { searchStart = ""; searchOpen = true },
            onSearchHold = { searchStart = settings.recentSearches.firstOrNull().orEmpty(); searchOpen = true },
            media = { NowPlayingBar(Modifier, onOpen) },
            tabs = if (tabbed) ({
                BottomTabs(
                    visibleTabs, tab.takeIf { it in visibleTabs } ?: visibleTabs.first(), queue.size,
                    onSelect = { id -> if (tab != id) tab = id },
                    // A tap on the tab you are on: out of a playlist or a page first, then back to the top.
                    onReselect = {
                        if (openPlaylist != null || page != null || courseUi.canGoBack) { openPlaylist = null; page = null; courseUi.folder = "" }
                        else scope.launch { listState.glideToTop(still) }
                    },
                )
            }) else null,
        )
        androidx.compose.material3.SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars)
                .padding(bottom = (if (nowId != null) 64.dp else 8.dp) + (if (tabbed) 72.dp else 4.dp)),
        ) { ObsiSnackbar(it) }
    }
}

/** The bar along the bottom while something plays. It reads the position itself, so only this bar redraws. */
@Composable
private fun NowPlayingBar(modifier: Modifier, onOpen: (String) -> Unit) {
    val app = LocalApp.current
    val player by app.player.state.collectAsState()
    val nowId = player.videoId
    MediaBar(
        visible = nowId != null, title = player.title, author = player.author, playing = player.playing,
        onOpen = { nowId?.let(onOpen) }, onToggle = { app.player.toggle() }, onStop = { app.player.stop() },
    ) {
        // A video is a wide picture. A circle would cut most of it away.
        LessonArt(nowId, Modifier.height(40.dp).aspectRatio(16 / 9f).clip(RoundedCornerShape(20.dp)))
    }
}

private fun readClipboard(ctx: Context): String? {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim()
}

@Composable
private fun PreviewCard(
    meta: VideoMeta,
    pinPlayer: Boolean,
    highlighting: Boolean,
    onPin: (Boolean) -> Unit,
    onHighlighting: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column {
            Box {
                LessonArt(meta.id, Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(MaterialTheme.shapes.extraLarge))
                if (meta.durationSec > 0) {
                    Text(
                        Transcripts.formatTime(meta.durationSec.toDouble()),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)
                            .clip(RoundedCornerShape(8.dp)).background(Color_scrim).padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = androidx.compose.ui.graphics.Color.White,
                    )
                }
            }
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(meta.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(meta.author, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = pinPlayer,
                        onClick = { onPin(!pinPlayer) },
                        label = { Text("Show video") },
                        leadingIcon = { Icon(Icons.Rounded.Videocam, null, Modifier.size(18.dp)) },
                    )
                    FilterChip(
                        selected = highlighting,
                        onClick = { onHighlighting(!highlighting) },
                        label = { Text("Highlighting") },
                        leadingIcon = { Icon(Icons.Rounded.BorderColor, null, Modifier.size(18.dp)) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onOpen, shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open reader")
                    }
                    TextButton(onClick = onDismiss) { Text("Not now") }
                }
            }
        }
    }
}

private val Color_scrim = androidx.compose.ui.graphics.Color(0xB3000000)

/** One lesson in a list: its picture, its title, and one quiet line with what matters about it. */
@Composable
private fun VideoRow(v: SavedVideo, onMore: (String) -> Unit, onHold: ((String) -> Unit)? = null, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(source, androidx.compose.material3.ripple(), onLongClick = { (onHold ?: onMore)(v.meta.id) }, onClick = onClick)
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LessonArt(v.meta.id, Modifier.width(104.dp).aspectRatio(16 / 9f).clip(RoundedCornerShape(Radius.thumb)), alpha = if (v.done) 0.5f else 1f)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(v.meta.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            // Most useful first, since a long line is cut at the end: how much is left (or how long), then
            // highlights, then who made it. Clipped lives in its sheet.
            val facts = RowLines.join(
                // A file's place is a word, so it has no time.
                when { v.done -> "Done"; v.meta.isFile -> null; else -> RowLines.left(v.positionSec, v.meta.durationSec.toDouble()) ?: RowLines.length(v.meta.durationSec.toDouble()) },
                RowLines.highlights(v.highlights.size),
                v.meta.author.takeIf { it.isNotBlank() },
            )
            if (facts.isNotEmpty()) Text(facts, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OfflineBadge(v.meta.id)
        }
        MoreButton { onMore(v.meta.id) }
    }
}

/** One playlist as a list row: its picture, its name, how many. */
@Composable
private fun PlaylistLine(p: Playlist, videos: List<SavedVideo>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistThumb(p, videos, Modifier.width(104.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            // How far through it you are, not just how big it is; an empty one says how to fill it.
            val done = remember(p.videoIds, videos) { val ids = p.videoIds.toHashSet(); videos.count { it.meta.id in ids && it.done } }
            Text(RowLines.list(p.videoIds.size, done, "Empty. Hold a lesson to add it"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EmptyShelf() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Nothing here yet", style = MaterialTheme.typography.titleMedium)
        Text(
            "Tap + to add a course.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlaylistCard(p: Playlist, videos: List<SavedVideo>, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(Modifier.width(168.dp).springPress(source).clickable(source, null, onClick = onClick)) {
        PlaylistThumb(p, videos, Modifier.fillMaxWidth())
        Text(p.title, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        Text(if (p.videoIds.isEmpty()) "Empty" else videoCount(p.videoIds.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One video as a card. Every sideways row uses it, so everything is one size. */
@Composable
private fun VideoCard(v: SavedVideo, onMore: (String) -> Unit, pinned: Boolean = false, showProgress: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.width(168.dp).springPress(source).combinedClickable(source, null, onLongClick = { onMore(v.meta.id) }, onClick = onClick),
    ) {
        Box {
            LessonArt(v.meta.id, Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(18.dp)))
            if (pinned) Icon(
                Icons.Rounded.PushPin, null, Modifier.align(Alignment.TopStart).padding(8.dp).size(16.dp),
                tint = androidx.compose.ui.graphics.Color.White,
            )
            if (showProgress && v.meta.durationSec > 0) {
                val frac = (v.positionSec / v.meta.durationSec).toFloat().coerceIn(0f, 1f)
                Box(
                    Modifier.align(Alignment.BottomStart).padding(10.dp).fillMaxWidth().height(4.dp)
                        .clip(CircleShape).background(androidx.compose.ui.graphics.Color(0x66000000)),
                ) { Box(Modifier.fillMaxWidth(frac).height(4.dp).background(MaterialTheme.colorScheme.primary)) }
            }
        }
        Text(v.meta.title, Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        Text(v.meta.author, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


/**
 * The tabs, as a floating bar at the bottom, the way Apple's own apps do it: an icon with a small name under
 * it, and a soft shape behind the chosen one that slides when you change tabs. The thumb reaches it, and the
 * top of the page is left for the page's name.
 */
@Composable
private fun BottomTabs(ids: List<String>, selected: String, queueCount: Int, onSelect: (String) -> Unit, onReselect: (String) -> Unit) =
    FloatingTabs(
        ids.map { id ->
            val n = 0
            TabItem(id, tabName(id), tabIcon(id), n.takeIf { it > 0 }?.toString())
        },
        selected, onSelect, onReselect = onReselect,
    )

/** A tab's name. Queue is not one you pick in Settings, so it is not in [HomeTabs]. */
private fun tabName(id: String) = HomeTabs[id] ?: QueueWords.title

/** How many lessons in [queue] are still in the library. */
internal fun queueWaiting(queue: List<String>, videos: List<SavedVideo>): Int {
    if (queue.isEmpty()) return 0
    val ids = videos.mapTo(HashSet()) { it.meta.id }
    return queue.count { it in ids }
}

private fun tabIcon(id: String) = when (id) {
    "feed" -> Icons.Rounded.Subscriptions
    "queue" -> Icons.Rounded.QueueMusic
    "files" -> Icons.Rounded.Folder
    "podcasts" -> Icons.Rounded.Podcasts
    else -> Icons.Rounded.VideoLibrary
}

/** A video you started: how far along it is, how much is left, and a button to call it finished. */
@Composable
private fun ContinueRow(v: SavedVideo, onMore: (String) -> Unit, onDone: (String) -> Unit, onHold: ((String) -> Unit)? = null, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val total = v.meta.durationSec.toDouble()
    // A file's place is a word, so its bar is by words.
    val frac = v.fraction()
    val minutes = kotlin.math.ceil((total - v.positionSec).coerceAtLeast(0.0) / 60).toInt()
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(source, androidx.compose.material3.ripple(), onLongClick = { (onHold ?: onMore)(v.meta.id) }, onClick = onClick)
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LessonArt(v.meta.id, Modifier.width(104.dp).aspectRatio(16 / 9f).clip(RoundedCornerShape(Radius.thumb)))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(v.meta.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(
                // The same line as every other row: how far and what is left ("71% · 5 min left", "2 h 13 min left"),
                // highlights, then who made it.
                RowLines.join(
                    when {
                        v.meta.isFile -> RowLines.reading(v.positionSec, v.meta.words)
                        total <= 0 -> "Stopped at " + Transcripts.formatTime(v.positionSec)
                        else -> RowLines.left(v.positionSec, total) ?: "${minutes.coerceAtLeast(1)} min left"
                    },
                    RowLines.highlights(v.highlights.size),
                    v.meta.author,
                ),
                Modifier.padding(top = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
            )
        }
        // How far along, at a glance: a ring that fills. Hold the row to mark it done.
        ValueRing("", frac, Modifier.padding(end = 12.dp), size = 24.dp, label = "${(frac * 100).toInt()}% done")
    }
}

/** A section title with a See all button that opens that section on its own page. */
@Composable
private fun SectionHeader(title: String, count: Int, always: Boolean = false, limit: Int = 2, onSeeAll: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // A row already shows two. See all earns its place only when there is more to see.
        if (always || count > limit) TextButton(onClick = onSeeAll) { Text("See all $count", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        else Spacer(Modifier.height(48.dp))
    }
}


/** The place of each list on Home, kept as plain text so it survives being saved: "index,offset,view". */
internal val ScrollPlacesSaver = androidx.compose.runtime.saveable.Saver<HashMap<String, IntArray>, ArrayList<String>>(
    save = { m -> ArrayList(m.map { (k, v) -> "${v[0]},${v[1]},$k" }) },
    restore = { list ->
        HashMap<String, IntArray>().also { m ->
            list.forEach { s ->
                val p = s.split(',', limit = 3)
                val i = p.getOrNull(0)?.toIntOrNull(); val o = p.getOrNull(1)?.toIntOrNull()
                if (p.size == 3 && i != null && o != null) m[p[2]] = intArrayOf(i, o)
            }
        }
    },
)
