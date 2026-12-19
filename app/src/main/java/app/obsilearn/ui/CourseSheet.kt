package app.obsilearn.ui

import app.obsi.core.ui.PrivateListRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.obsi.core.data.Omni
import app.obsi.core.obsidian.Sender
import app.obsi.core.obsidian.VaultNotes
import app.obsi.core.ui.ConfirmStep
import app.obsi.core.ui.GroupCard
import app.obsi.core.ui.ListRow
import app.obsi.core.ui.RowDivider
import app.obsi.core.ui.SheetHeader
import app.obsi.core.ui.SheetPages
import app.obsi.core.ui.SmoothSheet
import app.obsi.core.ui.TextStep
import app.obsilearn.ObsiLearnApp
import app.obsilearn.data.Course
import app.obsilearn.data.CourseLists
import app.obsilearn.data.ProgressNotes
import app.obsilearn.data.SavedVideo
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A short line with an Undo, for Home to show. A course hidden from its own page is gone from that page,
 * so the line about it is said on Home.
 */
object CourseNotice {
    val pending = MutableStateFlow<Pair<String, () -> Unit>?>(null)
    fun post(text: String, undo: () -> Unit) { pending.value = text to undo }
}

/**
 * Marks [ids] done or not done, and returns what puts every one back the way it was, done dates and all.
 * Many lessons at once are easy to tap by mistake, and a done date cannot be typed back in.
 */
fun ObsiLearnApp.setDoneWithUndo(ids: Collection<String>, done: Boolean): () -> Unit {
    val byId = library.videos.value.associateBy { it.meta.id }
    val before = ids.mapNotNull { id -> byId[id]?.let { id to it.doneAt } }.toMap()
    setDone(ids, done)
    return {
        library.editEach(before.mapValues { (_, at) -> { v: SavedVideo -> v.copy(doneAt = at, doneChangedAt = System.currentTimeMillis()) } })
    }
}

/** "Marked 12 done", "Marked as not done". */
fun doneWords(n: Int, done: Boolean): String =
    (if (n == 1) "Marked as " else "Marked $n ") + if (done) "done" else "not done"

/**
 * Everything you can do to one course, in one sheet: from a long press on its card, or from its page.
 * [onNotice] shows a line with Undo. [onHidden] runs after the course was hidden.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseSheet(courseId: String, onDismiss: () -> Unit, onNotice: (String, (() -> Unit)?) -> Unit, onHidden: () -> Unit = {}) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val data by app.courses.state.collectAsState()
    val videos by app.library.videos.collectAsState()
    val saved by app.offline.saved.collectAsState()
    val allRounds by app.rounds.state.collectAsState()
    val c = data.courses.firstOrNull { it.id == courseId }
    if (c == null) { LaunchedEffect(Unit) { onDismiss() }; return }
    val byId = remember(videos) { videos.associateBy { it.meta.id } }
    val p = remember(c, byId) { progressOf(c, byId) }
    val ids = remember(c) { c.lessons.map { it.id } }
    val round = (allRounds[courseId]?.current ?: 1) + 1
    var step by remember(courseId) { mutableStateOf<String?>(null) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    LaunchedEffect(step) { if (step != null) runCatching { sheet.expand() } }
    val scheme = MaterialTheme.colorScheme

    SmoothSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        SheetPages(step, onBack = { step = null }) { page ->
            when (page) {
                null -> Column(
                    Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CourseCover(app, c, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                (if (c.folder.isNotBlank()) c.folder + " · " else "") + "${p.done} of ${p.total} lessons",
                                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    GroupCard {
                        ListRow(Icons.Rounded.Edit, "Rename") { step = "rename" }
                        RowDivider()
                        ListRow(Icons.Rounded.DriveFileMove, "Move to folder", subtitle = c.folder.ifBlank { null }) { step = "move" }
                    }
                    if (p.total > 0) GroupCard {
                        val all = p.done == p.total
                        ListRow(if (all) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.CheckCircle, if (all) "Mark all not done" else "Mark all done") {
                            val undo = app.setDoneWithUndo(ids, !all)
                            onDismiss()
                            onNotice(doneWords(ids.size, !all), undo)
                        }
                        RowDivider()
                        ListRow(Icons.Rounded.Replay, "Start round $round") { step = "round" }
                    }
                    GroupCard {
                        ListRow(Icons.Rounded.Download, "Save offline", subtitle = ids.count { it in saved }.takeIf { it > 0 }?.let { "$it of ${ids.size} on this phone" }) { step = "offline" }
                        RowDivider()
                        ListRow(Icons.Rounded.Description, "Open the course note") {
                            val s = app.settings.value
                            if (!VaultNotes.hasVault(s)) android.widget.Toast.makeText(ctx, "Pick your vault folder first: Settings, then Obsidian.", android.widget.Toast.LENGTH_SHORT).show()
                            else {
                                val name = ProgressNotes.names(app.courses.courses)[c.id] ?: ProgressNotes.fileName(c)
                                Sender.openNote(ctx, VaultNotes.vaultName(s), app.notesFolder() + "/" + name)
                                onDismiss()
                            }
                        }
                        if (app.courses.source(c.sourceId)?.kind !in setOf("hub", "links", "feed")) {
                            RowDivider()
                            ListRow(Icons.Rounded.Tune, "Change how it is shown") { onDismiss(); SetupNav.open(c.sourceId) }
                        }
                    }
                    GroupCard {
                        if (c.hidden) ListRow(Icons.Rounded.Visibility, "Show on the courses page") {
                            app.courses.editCourse(c.id) { it.copy(hidden = false) }
                            onDismiss()
                        } else ListRow(Icons.Rounded.VisibilityOff, "Hide") {
                            app.courses.editCourse(c.id) { it.copy(hidden = true) }
                            CourseNotice.post("Hid ${c.title}") { app.courses.editCourse(c.id) { it.copy(hidden = false) } }
                            onDismiss()
                            onHidden()
                        }
                        PrivateListRow("course", c.id) { onDismiss(); onHidden() }
                    }
                }
                "rename" -> TextStep("Rename", initial = c.title, saveLabel = "Rename", onBack = { step = null }) { name ->
                    val old = c.title
                    app.courses.rename(c.id, name)
                    onDismiss()
                    onNotice("Renamed") { app.courses.rename(c.id, old) }
                }
                "move" -> FolderPicker(app, c, onBack = { step = null }) { path ->
                    val old = c.folder
                    app.courses.editCourse(c.id) { it.copy(folder = path) }
                    onDismiss()
                    onNotice(if (path.isBlank()) "Moved to the top" else "Moved to ${CourseLists.name(path)}") { app.courses.editCourse(c.id) { it.copy(folder = old) } }
                }
                "round" -> ConfirmStep(
                    "Start round $round?",
                    "Every lesson starts again, not done. Round ${round - 1} is kept, with ${p.done} of ${p.total} done. Highlights and notes stay.",
                    "Start round $round", "Cancel", onBack = { step = null },
                ) { app.startNewRound(c.id); onDismiss() }
                "offline" -> Column(
                    Modifier.navigationBarsPadding().padding(start = 8.dp, end = 20.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SheetHeader("Save offline", onBack = { step = null })
                    GroupCard(Modifier.padding(start = 12.dp)) {
                        ListRow(Icons.Rounded.Movie, "Save every lesson", subtitle = "Plays with no internet.") { app.offline.saveAll(ids, audioOnly = false); onDismiss() }
                        RowDivider()
                        ListRow(Icons.Rounded.Headphones, "Save the sound only", subtitle = "Much smaller. For listening.") { app.offline.saveAll(ids, audioOnly = true); onDismiss() }
                        if (ids.any { it in saved }) {
                            RowDivider()
                            ListRow(Icons.Rounded.DownloadDone, "Remove the copies", subtitle = "Frees the space. It still plays online.") { ids.forEach { app.offline.remove(it) }; onDismiss() }
                        }
                    }
                }
                else -> LaunchedEffect(page) { step = null }
            }
        }
    }
}

/**
 * Picks a folder for [course], by typing a few letters of it, like Obsidian's quick switcher. What you type
 * can also become a new folder, at the top or inside the folder the course is in. "/" makes folders inside folders.
 */
@Composable
private fun FolderPicker(app: ObsiLearnApp, course: Course, onBack: () -> Unit, onPick: (String) -> Unit) {
    val data by app.courses.state.collectAsState()
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(350); runCatching { focus.requestFocus() } }
    val all = remember(data) { CourseLists.allFolders(data.courses) }
    val typed = CourseLists.clean(q)
    val here = CourseLists.clean(course.folder)
    val found = if (typed.isEmpty()) all.filter { it != here }
    else all.filter { it != here }.mapNotNull { f -> Omni.fuzzy(f, typed)?.let { f to it.score } }.sortedByDescending { it.second }.map { it.first }
    Column(
        Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(start = 8.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetHeader("Move to folder", subtitle = course.title, onBack = onBack)
        Column(Modifier.padding(start = 12.dp).focusRequester(focus)) {
            PillField(q, { q = it }, "Find or make a folder", onDone = {
                when {
                    found.isNotEmpty() -> onPick(found.first())
                    typed.isNotEmpty() -> onPick(typed)
                }
            })
        }
        GroupCard(Modifier.padding(start = 12.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (typed.isNotEmpty() && all.none { it.equals(typed, true) }) {
                    FolderRow(Icons.Rounded.Add, "New folder \"$typed\"", null) { onPick(typed) }
                    if (here.isNotEmpty()) FolderRow(Icons.Rounded.Add, "New folder \"$typed\" in ${CourseLists.name(here)}", here) { onPick("$here/$typed") }
                }
                if (here.isNotEmpty() && typed.isEmpty()) FolderRow(Icons.Rounded.Home, "Top of the courses page", null) { onPick("") }
                found.take(40).forEach { f -> FolderRow(Icons.Rounded.Folder, CourseLists.name(f), CourseLists.parent(f).ifBlank { null }) { onPick(f) } }
                if (found.isEmpty() && typed.isEmpty() && here.isEmpty()) Text(
                    "No folders yet. Type a name to make one.",
                    Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FolderRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, under: String?, onClick: () -> Unit) =
    ListRow(title, under, icon, onClick = onClick)
