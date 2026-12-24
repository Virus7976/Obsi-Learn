package app.obsilearn.ui

import app.obsi.core.ui.notPrivate
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerticalAlignTop
import app.obsi.core.data.Omni
import app.obsi.core.folder.FolderShelf
import app.obsi.core.folder.FolderTree
import app.obsi.core.folder.FolderView
import app.obsi.core.lock.PrivateLock
import app.obsi.core.lock.PrivateMarks
import app.obsi.core.ui.FolderHeader
import app.obsi.core.ui.ObsiSnackbar
import app.obsi.core.ui.BulkActions
import app.obsi.core.ui.BulkRules
import app.obsi.core.ui.BulkWords
import app.obsi.core.ui.PickItem
import app.obsi.core.ui.QuickPick
import app.obsi.core.ui.SelectAction
import app.obsi.core.ui.SelectBar
import app.obsi.core.ui.undoNotice
import app.obsi.core.data.WATCH_LATER
import app.obsi.core.data.Usual
import app.obsi.core.data.ListFinish
import app.obsi.core.ui.FinishRow
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import app.obsi.core.ui.QueueAddedHost
import app.obsi.core.ui.FolderOptionsSheet
import app.obsi.core.ui.FolderRow
import app.obsi.core.ui.NewFolderSheet
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.MoreHoriz
import app.obsi.core.ui.BackRow
import app.obsi.core.ui.SortChip
import app.obsi.core.ui.SortChoice
import app.obsi.core.ui.ValueRing
import app.obsi.core.ui.StateRing
import app.obsi.core.ui.EmptyState
import app.obsi.core.ui.Radius
import app.obsi.core.ui.DrawerMenu
import app.obsi.core.ui.MenuItem
import app.obsi.core.ui.HoldItem
import app.obsi.core.ui.LibraryHoldMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.obsi.core.ui.SwipeAction
import app.obsi.core.ui.rememberSheetOrigin
import app.obsi.core.ui.sheetOrigin
import androidx.compose.material.icons.rounded.IosShare
import app.obsi.core.ui.SwipeDone
import app.obsi.core.ui.SwipeRow
import app.obsi.core.ui.doubleTapTo
import app.obsi.core.ui.glideToTop
import app.obsi.core.ui.onHold
import app.obsi.core.ui.reduceMotion
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.obsilearn.ObsiLearnApp
import app.obsilearn.data.Course
import app.obsilearn.data.CourseData
import app.obsilearn.data.CourseLists
import app.obsilearn.data.CoursePace
import app.obsilearn.data.CourseRounds
import app.obsilearn.data.CourseJump
import app.obsilearn.data.Lesson
import app.obsilearn.data.Module
import app.obsilearn.data.SavedVideo
import app.obsi.core.data.Transcripts
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/** How far a course is: done lessons, all lessons, the lesson to go on with, and when a lesson of it last played. */
data class CourseProgress(val done: Int, val total: Int, val next: Lesson?, val nextAt: Double, val lastPlayed: Long = 0L) {
    val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
    val percent: Int get() = (fraction * 100).toInt()
    val finished: Boolean get() = total > 0 && done == total
}

fun progressOf(c: Course, byId: Map<String, SavedVideo>): CourseProgress {
    val all = c.lessons
    val done = all.count { byId[it.id]?.done == true }
    val next = CourseLists.next(all, { byId[it]?.playedAt ?: 0L }, { byId[it]?.done == true })
    val last = all.maxOfOrNull { byId[it.id]?.playedAt ?: 0L } ?: 0L
    return CourseProgress(done, all.size, next, next?.let { byId[it.id]?.positionSec } ?: 0.0, last)
}

/** What the courses page keeps between frames: the folder you are in, what is unfolded, the course held down. */
@Stable
class CourseListState internal constructor(folderState: MutableState<String>) {
    var folder by folderState
    var showFinished by mutableStateOf(false)
    var showHidden by mutableStateOf(false)
    var sheetFor by mutableStateOf<String?>(null)
    /** The folder whose options are open. */
    var folderFor by mutableStateOf<String?>(null)
    /** Where a new folder goes, while its name is asked for. */
    var newFolderIn by mutableStateOf<String?>(null)
    /** The folders of courses, as they are now: the same folder system as every Obsi app. */
    internal var folders: FolderView = FolderView("courses", emptyList(), emptySet(), emptyList(), emptyList())

    internal var courses: List<Course> = emptyList()
    internal var hidden: List<Course> = emptyList()
    internal var progress: Map<String, CourseProgress> = emptyMap()
    internal var sort: String = CourseLists.RECENT
    internal var flipped: Boolean = false
    internal var data: CourseData = CourseData()
    internal var scanning: Set<String> = emptySet()

    /** Back goes up a folder first. */
    val canGoBack: Boolean get() = folder.isNotEmpty()
    fun back() { folder = FolderTree.parent(folder) }
}

/** The courses page's state, with each course's progress worked out once per change, not on every frame. */
@Composable
fun rememberCourseListState(app: ObsiLearnApp, courses: List<Course>, byId: Map<String, SavedVideo>): CourseListState {
    val folder = rememberSaveable { mutableStateOf("") }
    val state = remember { CourseListState(folder) }
    val learn by app.learn.state.collectAsState()
    val data by app.courses.state.collectAsState()
    val scanning by app.courses.scanning.collectAsState()
    // Private ones show while Settings › Private is open.
    val marks by PrivateMarks.inLists.collectAsState()
    val hidden = remember(data, marks) { data.courses.filter { it.hidden && !isPodcast(app, it) && !app.inPrivateFolder(it, marks) } }.notPrivate("course") { it.id }
    val records by FolderShelf.all.collectAsState()
    val unlocked by PrivateLock.unlocked.collectAsState()
    state.folders = remember(data, courses, records, marks, unlocked) { app.folderView(false, data.courses, courses.map { it.id }, records, marks, unlocked) }
    state.progress = remember(courses, hidden, byId) { (courses + hidden).associate { it.id to progressOf(it, byId) } }
    state.courses = courses
    state.hidden = hidden
    state.sort = learn.courseSort
    state.flipped = learn.courseSortFlipped
    state.data = data
    state.scanning = scanning
    // The folder you were in is gone (deleted, made private, or moved on another phone): up to one still there.
    LaunchedEffect(state.folders, state.folder) {
        while (state.folder.isNotEmpty() && !state.folders.has(state.folder)) state.folder = FolderTree.parent(state.folder)
    }
    return state
}

/** The sheet of the course held down on the courses page. Lines with Undo go to Home's snackbar. */
@Composable
fun CourseListSheets(ui: CourseListState) {
    val app = LocalApp.current
    val learn by app.learn.state.collectAsState()
    ui.sheetFor?.let { id -> CourseSheet(id, onDismiss = { ui.sheetFor = null }, onNotice = { t, undo -> if (undo != null) CourseNotice.post(t, undo) }) }
    ui.folderFor?.let { path ->
        FolderOptionsSheet(
            space = app.courseFolders, view = ui.folders, path = path, onDismiss = { ui.folderFor = null },
            onOpen = if (FolderTree.same(ui.folder, path)) null else ({ ui.folder = path }),
            onNewInside = { ui.newFolderIn = path },
            onMoved = { from, to -> FolderTree.moved(ui.folder, from, to)?.let { ui.folder = it } },
            onDeleted = { name, undo ->
                FolderTree.moved(ui.folder, path, FolderTree.parent(path))?.let { ui.folder = it }
                CourseNotice.post("Deleted $name", undo)
            },
            sort = if (learn.courseSort == CourseLists.TITLE) "az" else "",
        )
    }
    ui.newFolderIn?.let { inside ->
        NewFolderSheet(inside, onDismiss = { ui.newFolderIn = null }) { name ->
            if (app.courseFolders.create(inside, name).isNotEmpty()) ui.folder = inside
        }
    }
}

/** The courses on Home: the folders and courses where you are, sorted your way, finished ones last. */
fun LazyListScope.coursesSection(
    app: ObsiLearnApp,
    ui: CourseListState,
    query: String,
    onOpenCourse: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAdd: () -> Unit,
    onManage: () -> Unit,
) {
    val courses = ui.courses
    val progress = ui.progress
    fun p(c: Course) = progress[c.id] ?: CourseProgress(0, 0, null, 0.0)
    fun sorted(list: List<Course>) = CourseLists.sort(list, ui.sort, { p(it).lastPlayed }, { p(it).fraction }, { p(it).finished }).let { l ->
        if (!ui.flipped) l else l.partition { p(it).finished }.let { (done, open) -> open.reversed() + done }
    }
    val searching = query.isNotBlank()
    val here = if (searching) "" else ui.folder
    val fv = ui.folders
    val (folders, inHere) = if (searching) emptyList<String>() to courses.filter { c -> Omni.fuzzy(c.title, query.trim()) != null || c.lessons.any { it.title.contains(query.trim(), true) } }
    else {
        val ids = fv.itemsIn(here).toHashSet()
        fv.children(here, if (ui.sort == CourseLists.TITLE) "az" else "") to courses.filter { it.id in ids }
    }
    val byCourse = courses.associateBy { it.id }
    /** How far you are through every course in a folder and below it. */
    fun percentIn(f: String): Int {
        val under = fv.itemsUnder(f).mapNotNull { byCourse[it] }
        val total = under.sumOf { p(it).total }
        return if (total == 0) 0 else under.sumOf { p(it).done } * 100 / total
    }

    if (here.isNotEmpty()) item("courses-folder") {
        val spelled = fv.spell(here)
        FolderHeader(
            "Courses", spelled, fv.label(spelled, "course", "courses"), onBack = { ui.back() }, onGo = { ui.folder = it },
            trailing = { IconButton(onClick = { ui.folderFor = spelled }) { Icon(Icons.Rounded.MoreHoriz, "Folder options") } },
        )
    }
    item("courses-label") {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = if (here.isEmpty()) 18.dp else 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val n = if (searching) inHere.size else courses.size
            Text(
                if (here.isNotEmpty()) "" else when (n) { 0 -> ""; 1 -> "1 course"; else -> "$n courses" },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            if (courses.size > 1) SortChip(
                CourseLists.sorts.map { (id, label) -> SortChoice(id, label) }, ui.sort, !ui.flipped,
                { s, down -> app.learn.update { it.copy(courseSort = s, courseSortFlipped = !down) } },
            )
            if (!searching && courses.isNotEmpty()) IconButton(onClick = { ui.newFolderIn = here }) { Icon(Icons.Rounded.CreateNewFolder, "New folder") }
            IconButton(onClick = onManage) { Icon(Icons.Rounded.Tune, "Sources, transcripts and vault notes") }
        }
    }
    if (courses.isEmpty()) {
        item("courses-empty") {
            when {
                ui.data.sources.any { s -> s.id in ui.scanning } -> Quiet("Reading your courses…")
                ui.hidden.isNotEmpty() -> Quiet("Every course is hidden. Show them below.")
                else -> NoCourses(onAdd)
            }
        }
    }
    if (searching && inHere.isEmpty() && courses.isNotEmpty()) item("courses-none") { Quiet("No course matches \"$query\".") }

    items(folders, key = { "folder-" + it.lowercase() }) { f ->
        val pc = percentIn(f)
        FolderRow(
            FolderTree.name(f), fv.label(f, "course", "courses") + if (pc > 0) " · $pc% done" else "",
            fv.coverIds(f).mapNotNull { id -> byCourse[id]?.let { app.coverModel(it) } },
            onClick = { ui.folder = f }, onLongClick = { ui.folderFor = f },
            thumb = Modifier.size(56.dp),
        )
    }
    if (!searching && here.isNotEmpty() && folders.isEmpty() && inHere.isEmpty()) item("courses-folder-empty") {
        EmptyState(Icons.Rounded.Folder, "This folder is empty", "Hold a course and tap Move to a folder.")
    }
    val list = sorted(inHere)
    val open = list.filter { !p(it).finished }
    val finished = list.filter { p(it).finished }
    items(open, key = { "course-" + it.id }) { c ->
        CourseCard(app, c, p(c), onOpen = { onOpenCourse(c.id) }, onHold = { ui.sheetFor = c.id }, onPlay = onPlay)
    }
    if (finished.isNotEmpty()) {
        item("courses-finished") { FoldRow("Finished", finished.size, ui.showFinished || searching) { ui.showFinished = !ui.showFinished } }
        if (ui.showFinished || searching) items(finished, key = { "course-" + it.id }) { c ->
            CourseCard(app, c, p(c), onOpen = { onOpenCourse(c.id) }, onHold = { ui.sheetFor = c.id }, onPlay = onPlay)
        }
    }
    if (here.isEmpty() && !searching && ui.hidden.isNotEmpty()) {
        item("courses-hidden") { FoldRow("Hidden", ui.hidden.size, ui.showHidden) { ui.showHidden = !ui.showHidden } }
        if (ui.showHidden) items(ui.hidden, key = { "hidden-" + it.id }) { c ->
            Box(Modifier.alpha(0.6f)) {
                CourseCard(app, c, p(c), onOpen = { onOpenCourse(c.id) }, onHold = { ui.sheetFor = c.id }, onPlay = onPlay)
            }
        }
    }
}

@Composable
private fun Quiet(text: String) =
    Text(text, Modifier.padding(horizontal = 24.dp, vertical = 16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A quiet line that folds a group of courses away: Finished, Hidden. */
@Composable
private fun FoldRow(title: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$title · $count", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Fold" else "Unfold", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NoCourses(onAdd: () -> Unit) {
    EmptyState(
        Icons.Rounded.School, "Add your first course",
        "A folder on this phone, an SD card or USB stick, Google Drive, a NAS, a PC, or a link.",
        action = "Add a course", onAction = onAdd,
    )
}

/**
 * One course as a list row: its cover, its name, how many lessons you did and what is next, and a ring with
 * how far you are. A tap opens it; Pick up where you left off, above, is the one-tap way back in.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CourseCard(app: ObsiLearnApp, c: Course, p: CourseProgress, onOpen: () -> Unit, onHold: () -> Unit, @Suppress("UNUSED_PARAMETER") onPlay: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(onLongClick = onHold, onClick = onOpen)
            .padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CourseCover(app, c, Modifier.size(56.dp).clip(RoundedCornerShape(Radius.thumb)))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(c.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    if (p.total == 0) "No lessons" else "${p.done} of ${p.total} lessons",
                    p.next?.let { "Next: " + it.title },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (p.total > 0) ValueRing("${p.percent}", p.fraction, size = 36.dp, label = "${p.percent}% done")
    }
}

@Composable
fun CourseCover(app: ObsiLearnApp, c: Course, modifier: Modifier) {
    val stamp by app.coverStamp.collectAsState()
    val model = remember(c.cover, c.scannedAt, stamp) { app.coverModel(c) }
    Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        if (model != null) AsyncImage(model, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(
            c.title.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/** One course: its modules and lessons, and everything you can do with them. */
@Composable
fun CourseScreen(courseId: String, onBack: () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val data by app.courses.state.collectAsState()
    val videos by app.library.videos.collectAsState()
    val saved by app.offline.saved.collectAsState()
    val saving by app.offline.progress.collectAsState()
    val writing by app.transcriber.progress.collectAsState()
    val made by app.transcriber.done.collectAsState()
    val scanning by app.courses.scanning.collectAsState()
    val indexing by app.indexing.collectAsState()
    val allRounds by app.rounds.state.collectAsState()
    val rounds = allRounds[courseId] ?: CourseRounds()
    val course = data.courses.firstOrNull { it.id == courseId }
    if (course == null) { LaunchedEffect(Unit) { onBack() }; return }
    val byId = remember(videos) { videos.associateBy { it.meta.id } }
    val p = remember(course, byId) { progressOf(course, byId) }
    // Time left at this course's speed, and when you will likely finish at the pace you keep. Shown only when known.
    val learnSet by app.learn.state.collectAsState()
    val courseSpeed = learnSet.speeds[course.id] ?: 1f
    val left = remember(course, byId, courseSpeed) {
        CoursePace.left(
            course.lessons, courseSpeed,
            length = { l -> l.duration.takeIf { it > 0 } ?: byId[l.id]?.meta?.durationSec ?: 0 },
            heard = { l -> byId[l.id]?.positionSec ?: 0.0 },
            done = { l -> byId[l.id]?.done == true },
        )
    }
    val finishBy = remember(course, byId) {
        CoursePace.finishBy(course.lessons.mapNotNull { l -> byId[l.id]?.doneAt?.takeIf { it > 0 } }, p.total - p.done, System.currentTimeMillis())
    }
    // Only whether the file is there: decoding every transcript to check would stall the screen.
    // Kept, so coming back to the course does not make the transcript marks blink in again.
    var transcriptsSeen by rememberSaveable(courseId) { mutableStateOf<Set<String>>(emptySet()) }
    val hasTranscript by androidx.compose.runtime.produceState(transcriptsSeen, course.lessons, made) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            course.lessons.filter { it.subs.isNotBlank() || app.library.hasTranscript(it.id) }.mapTo(HashSet()) { it.id }
        }
        transcriptsSeen = value
    }
    var menu by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    var lessonSheet by remember { mutableStateOf<String?>(null) }
    var open by rememberSaveable(courseId) { mutableStateOf(setOf<String>()) }
    var picked by rememberSaveable(courseId) { mutableStateOf(listOf<String>()) }
    var searchOpen by rememberSaveable(courseId) { mutableStateOf(false) }
    var query by rememberSaveable(courseId) { mutableStateOf("") }
    val ids = remember(course) { course.lessons.map { it.id } }
    val offlineCount = remember(saved, ids) { ids.count { it in saved } }
    val selecting = picked.isNotEmpty()
    val pickedSet = remember(picked) { picked.toHashSet() }
    val snackbar = remember { SnackbarHostState() }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val still = reduceMotion()
    // A small "Added to queue" or "Playing next" from a lesson's menu, with Undo.
    QueueAddedHost(app.queue, snackbar)
    fun say(t: String) = android.widget.Toast.makeText(ctx, t, android.widget.Toast.LENGTH_SHORT).show()
    fun notice(text: String, undo: (() -> Unit)?) {
        if (undo != null) scope.undoNotice(snackbar, text, undo)
        else scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text, duration = SnackbarDuration.Short)
        }
    }
    /** Pins a lesson that is in the library to the top of Home, or unpins it, with Undo. */
    fun togglePin(id: String) {
        val was = app.library.get(id)?.pinned ?: return
        app.library.edit(id) { it.copy(pinned = !was) }
        scope.undoNotice(snackbar, if (was) "Unpinned" else "Pinned") { app.library.edit(id) { it.copy(pinned = was) } }
    }
    fun markDone(list: Collection<String>, done: Boolean) {
        val undo = app.setDoneWithUndo(list, done)
        notice(doneWords(list.size, done), undo)
    }
    fun togglePick(id: String) { picked = if (id in pickedSet) picked - id else picked + id }
    // A hold on a lesson: the same menu as on Home, out of the row, with Select several last. While picking, a
    // hold picks.
    var lessonHold by remember { mutableStateOf<String?>(null) }
    var lessonHoldOpen by remember { mutableStateOf(false) }
    var lessonStep by remember { mutableStateOf<String?>(null) }
    val lessonMenu: @Composable (String) -> Unit = { id ->
        if (lessonHold == id) {
            val close = { lessonHoldOpen = false }
            if (byId[id] != null) VideoHoldMenu(
                id, lessonHoldOpen, onDismiss = close, onOpen = { nav.openVideo(it) },
                onSheet = { step -> lessonStep = step; lessonSheet = id },
                onToggleDone = { x -> markDone(listOf(x), byId[x]?.done != true) },
                notice = { said, undo -> scope.undoNotice(snackbar, said, undo) },
                onSelect = { togglePick(id) },
            )
            // Not in the library yet: what works on any lesson.
            else LibraryHoldMenu(
                lessonHoldOpen, close,
                open = HoldItem("Play", Icons.Rounded.PlayArrow) { nav.openVideo(id) },
                done = HoldItem("Mark as done", Icons.Rounded.CheckCircle) { markDone(listOf(id), true) },
                more = HoldItem("More…", Icons.Rounded.MoreHoriz) { lessonSheet = id },
                onSelect = { togglePick(id) },
            )
        }
    }
    // The many-picked bar: what it is waiting on (a playlist, a tag, a category, or a yes to Remove).
    var addingToList by remember { mutableStateOf<List<String>?>(null) }
    var tagging by remember { mutableStateOf<List<String>?>(null) }
    var categorizing by remember { mutableStateOf<List<String>?>(null) }
    var removing by remember { mutableStateOf<List<String>?>(null) }
    // Every bulk action says what it did in the one-line notice, with Undo.
    fun bulkNotice(said: String, undo: () -> Unit) = scope.undoNotice(snackbar, said, undo)
    /** Changes each picked lesson in the library with [step]; Undo puts back what each one was. */
    fun editPicked(ids: List<String>, said: (Int) -> String, step: (SavedVideo) -> SavedVideo) {
        val before = ids.mapNotNull { app.library.get(it) }.associateBy { it.meta.id }
        val changing = before.values.filter { step(it) != it }.map { it.meta.id }
        if (changing.isEmpty()) return
        changing.forEach { id -> app.library.edit(id, step) }
        bulkNotice(said(changing.size)) { changing.forEach { id -> before[id]?.let { old -> app.library.edit(id) { old } } } }
    }

    BackHandler(enabled = selecting || searchOpen) {
        if (selecting) picked = emptyList() else { searchOpen = false; query = "" }
    }

    // Searching: only the lessons whose names have the letters typed, in course order, in their modules.
    val q = query.trim()
    val shown: List<Pair<Module, List<Lesson>>> = remember(course, q) {
        if (q.isEmpty()) course.modules.map { it to it.lessons }
        else course.modules.map { m -> m to m.lessons.filter { Omni.fuzzy(it.title, q) != null } }.filter { it.second.isNotEmpty() }
    }

    // Where was I: the lesson you are on, found in the list (its module opened first) and lit for a moment.
    var jumpTo by remember { mutableStateOf<String?>(null) }
    var lit by remember { mutableStateOf<String?>(null) }
    fun opened(m: Module) = course.modules.size == 1 || m.id in open ||
        (m.id !in open && "-" + m.id !in open && m.lessons.any { it.id == p.next?.id })
    fun whereWasI() {
        val id = p.next?.id ?: return
        val m = course.modules.firstOrNull { mm -> mm.lessons.any { it.id == id } } ?: return
        searchOpen = false; query = ""
        if (!opened(m)) open = (open - ("-" + m.id)) + m.id
        jumpTo = id
    }
    LaunchedEffect(jumpTo) {
        val id = jumpTo ?: return@LaunchedEffect
        // One frame, so the module that was just opened is in the list before it is counted.
        androidx.compose.runtime.withFrameNanos { }
        val mods = course.modules.map { m ->
            val owner = m.lessons.firstOrNull()?.id ?: course.lessons.firstOrNull()?.id
            CourseJump.Shown(m.lessons.map { it.id }, opened(m), m.resources.isNotEmpty() && owner != null)
        }
        CourseJump.index(mods, id, head = true, fold = course.modules.size > 2)?.let { i ->
            // A row of the lesson before stays in sight above it, so you see where you are in the module.
            val to = (i - 1).coerceAtLeast(0)
            if (still) listState.scrollToItem(to) else listState.animateScrollToItem(to)
            lit = id
            kotlinx.coroutines.delay(1400)
            lit = null
        }
        jumpTo = null
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // While picking, the bar slides down over this row (see SelectBar below).
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            // Double tap the course's name to go back to the top of a long course.
            Text(
                course.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).doubleTapTo("Scroll to top") { scope.launch { listState.glideToTop(still) } },
            )
            if (course.lessons.size > 8) IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) query = "" }) { Icon(Icons.Rounded.Search, "Find a lesson") }
            val moreFrom = rememberSheetOrigin()
            Box {
                // Work this menu started shows round its button: reading the source (no amount), reading the
                // files, and the course's transcripts.
                val reading = course.sourceId in scanning
                val jobs = listOfNotNull(indexing[course.id]) + ids.mapNotNull { writing[it] }
                StateRing(
                    visible = reading || jobs.isNotEmpty(), progress = if (jobs.isEmpty()) null else ringOf(jobs),
                ) {
                    IconButton(modifier = Modifier.sheetOrigin(moreFrom).semantics {
                            if (reading) stateDescription = "Reading the source"
                            else if (jobs.isNotEmpty()) stateDescription = "Working, ${(ringOf(jobs) * 100).toInt()}%"
                        }, onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                }
                DrawerMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    MenuRow("Course options", Icons.Rounded.Tune) { menu = false; sheet = true }
                    // Only when there is a place to go back to: the lesson you are on, somewhere down the list.
                    if (p.next != null && course.lessons.size > 6) MenuRow("Where was I", Icons.Rounded.MyLocation) { menu = false; whereWasI() }
                    // Every lesson in one zip, the notes for Obsidian, the highlights as one document.
                    MenuRow("Save and share…", Icons.Rounded.IosShare) { menu = false; LearnExport.course(course.id, moreFrom) }
                    MenuRow("Make all transcripts", Icons.Rounded.Subtitles) { menu = false; app.transcriber.start(ids) }
                    MenuRow("Make files searchable", Icons.Rounded.Search) { menu = false; app.indexFiles(course.id) { say(it) } }
                    MenuRow("Read the source again", Icons.Rounded.Refresh) { menu = false; app.rescan(course.sourceId) { say(it) } }
                }
            }
        }
        if (searchOpen && !selecting) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focus)) { PillField(query, { query = it }, "Find a lesson") }
        }
        // Every lesson done: one row at the foot offers the next course with lessons left, or to hide this one.
        val marksNow by PrivateMarks.inLists.collectAsState()
        val nextPool = remember(data, marksNow, course.id) {
            data.courses.filter { it.id == course.id || (!it.hidden && !isPodcast(app, it) && !app.inPrivateFolder(it, marksNow)) }
        }.notPrivate("course") { it.id }
        val finishOffer = remember(nextPool, byId, course) {
            ListFinish.offer(nextPool.map { c -> ListFinish.Part(c.id, c.title, c.lessons.map { it.id }) }, course.id, { byId[it]?.done == true }, canArchive = !course.hidden)
        }
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = 32.dp)) {
            if (q.isEmpty()) item("head") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CourseCover(app, course, Modifier.size(88.dp).clip(RoundedCornerShape(18.dp)))
                        Spacer(Modifier.width(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                (if (rounds.current > 1) "Round ${rounds.current} · " else "") + "${p.done} of ${p.total} lessons done",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                "${course.modules.size} module${if (course.modules.size == 1) "" else "s"} · ${p.percent}%" +
                                    (if (offlineCount > 0) " · $offlineCount offline" else ""),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!p.finished && (left != null || finishBy != null)) Text(
                                listOfNotNull(left?.let { CoursePace.leftWords(it, courseSpeed) }, finishBy?.let { "done around " + finishWords(it) })
                                    .joinToString(" · ").replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // Tap the bar to find the lesson you are on in the list.
                    LinearProgressIndicator(
                        progress = { p.fraction },
                        modifier = Modifier.fillMaxWidth().clip(CircleShape)
                            .then(if (p.next != null) Modifier.clickable(onClickLabel = "Where was I") { whereWasI() }.padding(vertical = 6.dp) else Modifier)
                            .height(6.dp).clip(CircleShape),
                        drawStopIndicator = {},
                    )
                    if (p.finished) {
                        FilledTonalButton(onClick = { sheet = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Replay, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Finished. Start round ${rounds.current + 1}")
                        }
                    }
                    if (rounds.past.isNotEmpty()) Text(
                        rounds.past.reversed().joinToString("\n") { r ->
                            "Round ${r.n}: ${r.done} of ${r.total} done, " + roundDate(r.started) + " to " + roundDate(r.finished)
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    p.next?.let { n ->
                        // Hold it when you know this one already: it is marked done (with Undo) and the next takes its place.
                        FilledTonalButton(
                            onClick = { nav.openVideo(n.id) },
                            modifier = Modifier.fillMaxWidth().onHold("Mark done and skip") { markDone(listOf(n.id), true) },
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                (if (p.nextAt >= 5) "Go on: " else if (p.done == 0) "Start: " else "Next: ") + n.title,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (p.total == 0) Text("No lessons in this course yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (q.isNotEmpty() && shown.isEmpty()) item("none") {
                Text("No lesson matches \"$q\".", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            fun isOpen(m: Module) = q.isNotEmpty() || course.modules.size == 1 || m.id in open ||
                (m.id !in open && "-" + m.id !in open && m.lessons.any { it.id == p.next?.id })
            if (q.isEmpty() && course.modules.size > 2) item("fold") {
                val allOpen = course.modules.all { isOpen(it) }
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        open = if (allOpen) course.modules.mapTo(HashSet()) { "-" + it.id } else course.modules.mapTo(HashSet()) { it.id }
                    }) { Text(if (allOpen) "Fold all" else "Unfold all", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            for ((m, lessons) in shown) {
                val expanded = isOpen(m)
                item("m-" + m.id) {
                    // Swipe a module right to mark all its lessons done, or not done. Its menu has the same.
                    val mIds = m.lessons.map { it.id }
                    val mDone = mIds.isNotEmpty() && mIds.all { byId[it]?.done == true }
                    SwipeRow(
                        start = if (mIds.isEmpty()) null else SwipeAction(
                            if (mDone) "Mark module not done" else "Mark module done", Icons.Rounded.CheckCircle,
                        ) { markDone(mIds, !mDone) },
                        end = null,
                        enabled = !selecting,
                    ) {
                        ModuleHeader(app, m, byId, expanded, onDone = { list, done -> markDone(list, done) }, onToggle = {
                            open = if (expanded) (open - m.id) + ("-" + m.id) else (open - ("-" + m.id)) + m.id
                        })
                    }
                }
                if (expanded) {
                    items(lessons, key = { "l-" + it.id }) { l ->
                        // Swipe a lesson: right for Done (or Not done), left for Pin (or Unpin) once it is in the
                        // library. The tick and the hold menu do the same; Play next is in the hold menu.
                        val lv = byId[l.id]
                        Box {
                        SwipeDone(
                            done = lv?.done == true,
                            onToggle = { markDone(listOf(l.id), lv?.done != true) },
                            pinned = lv?.pinned == true,
                            onPin = if (lv == null) null else ({ togglePin(l.id) }),
                            enabled = !selecting,
                        ) {
                        LessonRow(
                            app, l, byId[l.id], saved[l.id], saving[l.id], writing[l.id], l.id in hasTranscript, rounds.times(l.id),
                            selecting = selecting, picked = l.id in pickedSet || l.id == lit,
                            onOpen = { if (selecting) togglePick(l.id) else nav.openVideo(l.id) },
                            onHold = { if (selecting) togglePick(l.id) else { lessonHold = l.id; lessonHoldOpen = true } },
                            onTick = { markDone(listOf(l.id), byId[l.id]?.done != true) },
                            onMore = { lessonSheet = l.id },
                        )
                        }
                        lessonMenu(l.id)
                        }
                    }
                    val owner = m.lessons.firstOrNull()?.id ?: course.lessons.firstOrNull()?.id
                    if (q.isEmpty() && m.resources.isNotEmpty() && owner != null) item("r-" + m.id) { Files(app, owner, m.resources) }
                }
            }
            val offer = finishOffer
            if (q.isEmpty() && !selecting && offer != null) item("finish") {
                FinishRow(offer, p.total, archive = "Hide this course", onClick = {
                    when (offer) {
                        is ListFinish.Offer.Next -> { onBack(); nav.openCourse(offer.id) }
                        ListFinish.Offer.Archive -> {
                            app.courses.editCourse(course.id) { it.copy(hidden = true) }
                            CourseNotice.post("Hid ${course.title}") { app.courses.editCourse(course.id) { it.copy(hidden = false) } }
                            onBack()
                        }
                    }
                })
            }
        }
    }
        // Picking lessons: the same bar as in every Obsi app. Done and Queue on top, the rest of a lesson's menu in ⋮.
        SelectBar(
            picking = selecting, count = picked.size, onCancel = { picked = emptyList() },
            actions = run {
                val inLib = picked.mapNotNull { byId[it] }
                val later = app.playlists.get(WATCH_LATER)?.videoIds.orEmpty().toSet()
                BulkActions(
                    done = { markDone(picked, true); picked = emptyList() },
                    playNext = { app.queue.playNext(BulkRules.inPickedOrder(picked)); picked = emptyList() },
                    addToQueue = { app.queue.addToEnd(BulkRules.inPickedOrder(picked)); picked = emptyList() },
                    move = if (inLib.isNotEmpty()) ({ addingToList = inLib.map { it.meta.id } }) else null,
                    moveLabel = "Add to a playlist", moveIcon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    later = if (inLib.any { it.meta.id !in later }) ({
                        val add = inLib.map { it.meta.id }.filter { it !in later }
                        app.playlists.watchLater()
                        add.forEach { app.playlists.addVideo(WATCH_LATER, it) }
                        bulkNotice(BulkWords.later(add.size, "Watch later")) { add.forEach { app.playlists.removeVideo(WATCH_LATER, it) } }
                        picked = emptyList()
                    }) else null,
                    notDone = if (BulkRules.offerOff(inLib) { it.done }) ({ markDone(picked, false); picked = emptyList() }) else null,
                    pin = if (BulkRules.offerOn(inLib) { it.pinned }) ({ editPicked(picked, BulkWords::pinned) { it.copy(pinned = true) }; picked = emptyList() }) else null,
                    unpin = if (BulkRules.offerOff(inLib) { it.pinned }) ({ editPicked(picked, BulkWords::unpinned) { it.copy(pinned = false) }; picked = emptyList() }) else null,
                    tag = if (inLib.isNotEmpty()) ({ tagging = picked }) else null,
                    category = if (inLib.isNotEmpty()) ({ categorizing = picked }) else null,
                    download = if (picked.any { it !in saved }) ({
                        val add = picked.filter { it !in saved }
                        app.offline.saveAll(add, audioOnly = false)
                        bulkNotice(BulkWords.downloading(add.size)) { add.forEach { app.offline.remove(it) } }
                        picked = emptyList()
                    }) else null,
                    removeDownload = if (picked.any { it in saved }) ({
                        val gone = picked.filter { it in saved }
                        gone.forEach { app.offline.remove(it) }
                        bulkNotice(BulkWords.downloadsRemoved(gone.size)) { app.offline.saveAll(gone, audioOnly = false) }
                        picked = emptyList()
                    }) else null,
                    removeDownloadLabel = "Remove offline copy",
                    extra = listOfNotNull(
                        SelectAction(Icons.Rounded.VerticalAlignTop, "Select up to here") { picked = CourseLists.upTo(course.lessons, pickedSet).toList() },
                        SelectAction(Icons.Rounded.Subtitles, "Make transcripts") { app.transcriber.start(picked); picked = emptyList() },
                        if (picked.size == 1) SelectAction(Icons.Rounded.Sell, "Note, tags, queue") { lessonSheet = picked.first(); picked = emptyList() } else null,
                        if (picked.size == 1) SelectAction(Icons.Rounded.IosShare, "Save and share") { LearnExport.lesson(picked.first()); picked = emptyList() } else null,
                    ),
                    selectAll = { picked = ids },
                    remove = if (inLib.isNotEmpty()) ({ removing = inLib.map { it.meta.id }; picked = emptyList() }) else null,
                    removeLabel = "Remove from ObsiLearn",
                ).toSelectActions()
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp)) { ObsiSnackbar(it) }
    }
    addingToList?.let { list ->
        // The playlist you add to last (or most) comes first, as in a lesson's own menu.
        val lists = remember(list) {
            val all = app.playlists.all.value.filter { !it.folder && it.id != WATCH_LATER }
            val usual = Usual.guess(ctx, Usual.LIST, all.map { it.id })
            all.sortedByDescending { it.id == usual }
        }
        QuickPick(
            if (list.size == 1) "Add to a playlist" else "Add ${list.size} to a playlist", lists.map { PickItem(it.id, it.title) }, null,
            onPick = { p ->
                addingToList = null
                val target = lists.firstOrNull { it.id == p.id } ?: app.playlists.create(p.title.trim())
                Usual.used(ctx, Usual.LIST, target.id)
                val add = list.filter { it !in target.videoIds }
                if (add.isNotEmpty()) {
                    app.playlists.addVideos(target.id, add)
                    bulkNotice(if (add.size == 1) "Added to ${target.title}" else "Added ${add.size} to ${target.title}") { add.forEach { app.playlists.removeVideo(target.id, it) } }
                }
            },
            onDismiss = { addingToList = null },
            placeholder = "Find or name a playlist", allowTyped = true, typedTitle = { "New playlist \"$it\"" },
        )
    }
    tagging?.let { list ->
        val known = remember(videos) { videos.flatMap { it.tags }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() } }
        QuickPick(
            if (list.size == 1) "Add a tag" else "Add a tag to ${list.size}", known.map { PickItem(it, "#$it") }, null,
            onPick = { p ->
                val t = p.id.trim().removePrefix("#").replace(' ', '-')
                tagging = null
                if (t.isNotEmpty()) editPicked(list, { n -> BulkWords.tagged(n, t) }) { v -> if (v.tags.any { it.equals(t, true) }) v else v.copy(tags = v.tags + t) }
            },
            onDismiss = { tagging = null },
            placeholder = "Find or type a tag", allowTyped = true, typedTitle = { "New tag #$it" },
        )
    }
    categorizing?.let { list ->
        val known = remember(videos) { videos.map { it.category }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() } }
        QuickPick(
            if (list.size == 1) "Set the category" else "Set the category of ${list.size}", known.map { PickItem(it, it) }, null,
            onPick = { p -> val c = p.id.trim(); categorizing = null; editPicked(list, { n -> BulkWords.category(n, c) }) { it.copy(category = c) } },
            onDismiss = { categorizing = null },
            placeholder = "Find or type a category", allowTyped = true, typedTitle = { "New category \"$it\"" },
        )
    }
    // Remove asks first, like a single lesson's Remove: highlights and saved audio leave the phone.
    removing?.let { list ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(if (list.size == 1) "Remove this lesson?" else "Remove ${list.size} lessons?") },
            text = { Text("Their highlights and saved audio are removed from this phone. Your Obsidian notes stay.") },
            confirmButton = { TextButton(onClick = { removing = null; list.forEach { app.removeVideo(it) } }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Keep") } },
        )
    }
    if (sheet) CourseSheet(course.id, onDismiss = { sheet = false }, onNotice = { t, u -> notice(t, u) }, onHidden = onBack)
    lessonSheet?.let { id -> VideoActionsSheet(id, startStep = lessonStep, onDismiss = { lessonSheet = null; lessonStep = null }) }
}

private fun roundDate(ms: Long): String =
    java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))

/** One ring for many jobs: their mean, with one still waiting (negative) counted as not started. */
private fun ringOf(jobs: List<Float>): Float = if (jobs.isEmpty()) 0f else jobs.sumOf { it.coerceIn(0f, 1f).toDouble() }.toFloat() / jobs.size

@Composable
private fun MenuRow(text: String, icon: ImageVector, onClick: () -> Unit) =
    MenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)

@Composable
private fun ModuleHeader(
    app: ObsiLearnApp,
    m: Module,
    byId: Map<String, SavedVideo>,
    expanded: Boolean,
    onDone: (List<String>, Boolean) -> Unit,
    onToggle: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val ids = m.lessons.map { it.id }
    val done = ids.count { byId[it]?.done == true }
    val saving by app.offline.progress.collectAsState()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(start = 20.dp, end = 4.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(m.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("$done of ${ids.size} done", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (ids.isNotEmpty()) LinearProgressIndicator(
                progress = { done.toFloat() / ids.size }, modifier = Modifier.fillMaxWidth(0.5f).height(3.dp).clip(CircleShape), drawStopIndicator = {},
            )
        }
        if (ids.isNotEmpty()) Box {
            // The module's lessons being saved for offline: one ring round its menu, which started them.
            val saves = ids.mapNotNull { saving[it] }
            StateRing(
                visible = saves.isNotEmpty(), progress = ringOf(saves),
            ) {
                IconButton(modifier = Modifier.semantics { if (saves.isNotEmpty()) stateDescription = "Saving, ${(ringOf(saves) * 100).toInt()}%" }, onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Module options") }
            }
            DrawerMenu(expanded = menu, onDismissRequest = { menu = false }) {
                MenuRow(if (done == ids.size) "Mark module not done" else "Mark module done", Icons.Rounded.CheckCircle) {
                    menu = false; onDone(ids, done != ids.size)
                }
                MenuRow("Save module for offline", Icons.Rounded.Download) { menu = false; app.offline.saveAll(ids, false) }
                MenuRow("Save module as audio only", Icons.Rounded.Headphones) { menu = false; app.offline.saveAll(ids, true) }
                MenuRow("Make transcripts", Icons.Rounded.Subtitles) { menu = false; app.transcriber.start(ids) }
            }
        }
        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (expanded) "Fold" else "Unfold", Modifier.padding(end = 12.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LessonRow(
    app: ObsiLearnApp,
    l: Lesson,
    v: SavedVideo?,
    offlineMode: String?,
    saving: Float?,
    writing: Float?,
    hasTranscript: Boolean,
    watched: Int,
    selecting: Boolean,
    picked: Boolean,
    onOpen: () -> Unit,
    onHold: () -> Unit,
    onTick: () -> Unit,
    onMore: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val done = v?.done == true
    val pos = v?.positionSec ?: 0.0
    val dur = v?.meta?.durationSec ?: 0
    Row(
        Modifier.fillMaxWidth()
            .background(if (picked) scheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onLongClickLabel = if (selecting) "Pick" else "Actions", onLongClick = onHold, onClick = onOpen)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp).animateContentSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) IconButton(onClick = onOpen) {
            Icon(if (picked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, if (picked) "Selected" else "Not selected", tint = if (picked) scheme.primary else scheme.outline)
        } else IconButton(onClick = onTick) {
            Icon(
                if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                if (done) "Done. Tap to mark not done." else "Not done. Tap to mark done.",
                tint = if (done) scheme.primary else scheme.outline,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(l.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Most useful first, since the line is cut at the end: how much is left, then highlights, then the rest.
            val bits = buildList {
                when {
                    done -> add("Done")
                    l.kind == "doc" -> add("Reading")
                    pos >= 5 && dur > 0 -> add(Transcripts.formatTime((dur - pos).coerceAtLeast(0.0)) + " left")
                    pos >= 5 -> add("At " + Transcripts.formatTime(pos))
                    dur > 0 -> add(Transcripts.formatTime(dur.toDouble()))
                }
                val n = v?.highlights?.size ?: 0
                if (n > 0) add("$n highlight" + if (n == 1) "" else "s")
                if (l.kind == "audio") add("Audio")
                if (offlineMode == "video" || offlineMode == "files") add("Offline") else if (offlineMode == "audio") add("Offline audio")
                if (watched > 1) add("Watched $watched times")
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasTranscript) Icon(Icons.Rounded.Subtitles, "Has a transcript", Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                if (l.resources.isNotEmpty() || l.page.isNotBlank()) Icon(Icons.Rounded.AttachFile, "Has files", Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!done && pos >= 5 && dur > 0) LinearProgressIndicator(
                progress = { (pos / dur).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(0.6f).height(3.dp).clip(CircleShape), drawStopIndicator = {},
            )
        }
        if (!selecting) Box {
            // Saving or a transcript going on shows as a ring round the menu that started it, not as words.
            val work = saving ?: writing
            StateRing(
                visible = work != null, progress = work?.coerceAtLeast(0f),
            ) {
                IconButton(modifier = Modifier.semantics {
                        when {
                            saving != null -> stateDescription = if (saving < 0) "Waiting to save" else "Saving, ${(saving * 100).toInt()}%"
                            writing != null -> stateDescription = if (writing < 0) "Waiting for transcript" else "Transcript, ${(writing * 100).toInt()}%"
                        }
                    }, onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Lesson options") }
            }
            DrawerMenu(expanded = menu, onDismissRequest = { menu = false }) {
                MenuRow("Note, tags, queue", Icons.Rounded.Sell) { menu = false; onMore() }
                if (l.media.isBlank() && (l.page.isNotBlank() || l.resources.isNotEmpty())) {
                    if (offlineMode == null) MenuRow("Save for offline", Icons.Rounded.Download) { menu = false; app.offline.saveAll(listOf(l.id), false) }
                    else MenuRow("Remove offline copy", Icons.Rounded.DownloadDone) { menu = false; app.offline.remove(l.id) }
                }
                if (l.media.isNotBlank()) {
                    if (offlineMode != "video") MenuRow("Save for offline", Icons.Rounded.Download) { menu = false; app.offline.saveAll(listOf(l.id), false) }
                    if (offlineMode != "audio" && l.kind == "video") MenuRow("Save audio only", Icons.Rounded.Headphones) { menu = false; app.offline.saveAll(listOf(l.id), true) }
                    if (offlineMode != null) MenuRow("Remove offline copy", Icons.Rounded.DownloadDone) { menu = false; app.offline.remove(l.id) }
                    if (saving != null) MenuRow("Stop saving", Icons.Rounded.DownloadDone) { menu = false; app.offline.cancel(l.id) }
                    MenuRow(if (hasTranscript) "Make the transcript again" else "Make a transcript", Icons.Rounded.Subtitles) {
                        menu = false; app.transcriber.start(listOf(l.id), redo = hasTranscript)
                    }
                    if (writing != null) MenuRow("Stop the transcript", Icons.Rounded.Subtitles) { menu = false; app.transcriber.cancel(l.id) }
                }
                if (l.page.isNotBlank()) MenuRow("Open the lesson page", Icons.Rounded.Description) { menu = false; openFile(ctx, app, l.id, l.page, l.title, "html") }
                if (l.resources.isNotEmpty()) {
                    HorizontalDivider()
                    // A long list gets a box to type in, like every picker in the Obsi apps.
                    var find by remember { mutableStateOf("") }
                    if (l.resources.size > 6) Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { PillField(find, { find = it }, "Find a file") }
                    val files = if (find.isBlank()) l.resources
                    else l.resources.mapNotNull { r -> Omni.fuzzy(r.title, find.trim())?.let { r to it.score } }.sortedByDescending { it.second }.map { it.first }
                    files.forEach { r -> MenuRow(r.title + " (" + r.ext.uppercase() + ")", Icons.Rounded.AttachFile) { menu = false; openFile(ctx, app, l.id, r.uri, r.title, r.ext) } }
                }
            }
        }
    }
}

@Composable
private fun Files(app: ObsiLearnApp, lessonId: String, files: List<app.obsilearn.data.Resource>) {
    val ctx = LocalContext.current
    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Files", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        files.forEach { r ->
            Surface(onClick = { openFile(ctx, app, lessonId, r.uri, r.title, r.ext) }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AttachFile, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(r.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r.ext.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** "Friday" within the week, else "Jan 4": when a course will likely be done. */
internal fun finishWords(at: Long, now: Long = System.currentTimeMillis()): String {
    val day = 24L * 60 * 60 * 1000
    val days = (at - now + day / 2) / day
    if (days < 1) return "today"
    val pattern = if (days < 7) "EEEE" else "MMM d"
    return java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(java.util.Date(at))
}
