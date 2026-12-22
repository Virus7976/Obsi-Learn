package app.obsilearn.ui

import app.obsi.core.ui.SearchField
import app.obsi.core.ui.DrawerMenu
import app.obsi.core.ui.MenuItem
import app.obsi.core.ui.Caption
import app.obsi.core.ui.ConfirmStep
import app.obsi.core.ui.EmptyState
import app.obsi.core.ui.GroupCard
import app.obsi.core.ui.ListRow
import app.obsi.core.ui.NoticeCard
import app.obsi.core.ui.NoticeTone
import app.obsi.core.ui.ObsiField
import app.obsi.core.ui.PillButton
import app.obsi.core.ui.PillTone
import app.obsi.core.ui.RoundIconButton
import app.obsi.core.ui.RowAction
import app.obsi.core.ui.SheetHeader
import app.obsi.core.ui.SmoothSheet
import app.obsi.core.ui.Space
import app.obsi.core.ui.StateRing
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.combinedClickable
import app.obsi.core.data.Omni
import app.obsi.core.data.readWhen
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.foundation.layout.Box
import app.obsilearn.data.SourceRules
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.obsilearn.data.Drive
import app.obsilearn.data.Layout
import app.obsilearn.data.Source
import app.obsilearn.data.SourceErrors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Each kind of source: id, name, what it is for, and its icon. */
private data class Kind(val id: String, val title: String, val about: String, val icon: ImageVector)

private val kinds = listOf(
    Kind("folder", "Folder on this phone", "Also an SD card, a USB stick, or a cloud app that shows its folders", Icons.Rounded.Folder),
    Kind("gdrive", "Google Drive", "A folder the Drive app keeps offline", Icons.Rounded.Cloud),
    Kind("webdav", "NAS or cloud (WebDAV)", "Synology, QNAP, Nextcloud, ownCloud, pCloud, Koofr and more", Icons.Rounded.Storage),
    Kind("smb", "Windows or NAS share", "A shared folder on your Wi-Fi (SMB)", Icons.Rounded.Dns),
    Kind("hub", "Imperium PC hub", "The desktop hub on your PC", Icons.Rounded.Computer),
    Kind("web", "Web folder", "A web page that lists the files", Icons.Rounded.Language),
    Kind("feed", "Podcast or feed", "An RSS or Atom feed with audio or video", Icons.Rounded.Podcasts),
    Kind("links", "Video links", "Paste links, or share files here from any app", Icons.Rounded.Link),
)

fun kindName(id: String) = kinds.firstOrNull { it.id == id }?.title ?: id

/**
 * "Add a course": pick where the videos are, then fill in what that place needs.
 * With [editing], the same forms change a source you have: its address, sign-in or name. Its id stays,
 * so its courses keep their progress.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AddSourceSheet(onDismiss: () -> Unit, editing: Source? = null) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    var kind by remember { mutableStateOf(editing?.kind) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf<String?>(null) }
    val found by app.courses.found.collectAsState()
    // The app's own context: a slow scan can end after the sheet is closed.
    fun say(t: String) = android.widget.Toast.makeText(app, t, android.widget.Toast.LENGTH_LONG).show()
    // Closed while a scan runs: the scan goes on, and how it went is said in a toast.
    val shown = remember { booleanArrayOf(true) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { shown[0] = false } }

    /** Saves the changes to [editing] and reads it again. When it cannot be read, the old details come back. */
    fun save(changed: Source) {
        val old = editing ?: return
        busy = true; error = null; reading = old.id
        val s = SourceErrors.cleanAddress(changed.copy(id = old.id, kind = old.kind))
        app.courses.editSource(old.id) { s }
        app.appScope.launch(Dispatchers.Main) {
            val r = runCatching { app.courses.scan(old.id) }
            busy = false; reading = null
            r.onSuccess { n ->
                say(if (n == 1) "Saved. Found 1 course." else "Saved. Found $n courses.")
                if (shown[0]) onDismiss()
            }.onFailure { e ->
                app.courses.editSource(old.id) { old }
                val why = SourceErrors.say(e, s)
                if (shown[0]) error = why else say("Could not save ${old.name}. $why")
            }
        }
    }

    /** Saves the source, reads it, and closes when courses were found. */
    fun add(given: Source) {
        if (editing != null) { save(given); return }
        // The address says what it is. An smb:// address in the WebDAV form is a share, and the other way round.
        // Typed forms are tidied first: \\NAS\share, %20 in a share address, spaces in a web address.
        val s = SourceErrors.kindFor(SourceErrors.cleanAddress(given))
        // The same place twice would show every course twice.
        SourceRules.duplicateOf(app.courses.state.value.sources, s)?.let { had ->
            error = "That is already added, as ${had.name}. Reading it again now."
            app.rescan(had.id) { say(it) }
            return
        }
        busy = true; error = null; reading = s.id
        var s0 = s
        if (s.kind != given.kind) say(if (s.kind == "smb") "That is a shared-folder (SMB) address, so ObsiLearn uses it as one." else "That is a web address, so ObsiLearn uses WebDAV.")
        app.courses.addSource(s)
        // In the app's scope, not the sheet's: closing the sheet must not stop the scan halfway.
        app.appScope.launch(Dispatchers.Main) {
            var r = runCatching { app.courses.scan(s.id) }
            // Many home servers speak plain http. An https address to one of them fails at once, so try http.
            val plain = SourceErrors.plainHttpFor(s.uri, r.exceptionOrNull())
            if (plain != null) {
                app.courses.editSource(s.id) { it.copy(uri = plain) }
                val again = runCatching { app.courses.scan(s.id) }
                if (again.isSuccess) say("That server uses http, not https. ObsiLearn changed the address.")
                r = again
            }
            // A NAS with WebDAV off often has the same folder as a shared folder. Try that before giving up.
            if (s.kind == "webdav" && SourceErrors.notWebDav(r.exceptionOrNull())) {
                SourceErrors.smbFor(s)?.let { smb ->
                    app.courses.removeSource(s.id)
                    app.courses.addSource(smb)
                    reading = smb.id
                    val again = runCatching { app.courses.scan(smb.id) }
                    if (again.isSuccess) { say("WebDAV is off on that NAS, so ObsiLearn opened the same folder as a shared folder (SMB)."); s0 = smb; r = again }
                    else app.courses.removeSource(smb.id)
                }
            }
            busy = false; reading = null
            val s = s0
            r.onSuccess { n ->
                if (n == 0) {
                    val why = "No lessons found there. Check that it has video, audio or document files, and that you picked the course folder."
                    if (shown[0]) error = why else say(why)
                    app.courses.removeSource(s.id)
                } else {
                    say(if (n == 1) "Added 1 course." else "Added $n courses.")
                    if (shown[0]) onDismiss()
                    // Folders can be read many ways: ask how you want this one shown.
                    if (s.kind !in setOf("hub", "links", "feed")) SetupNav.open(s.id)
                }
            }.onFailure { e ->
                val why = SourceErrors.say(e, s)
                if (shown[0]) error = why else say("Could not add ${s.name}. $why")
                app.courses.removeSource(s.id)
            }
        }
    }
    fun newId(k: String) = k + "-" + System.currentTimeMillis().toString(36)

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) { if (editing == null) kind = null; return@rememberLauncherForActivityResult }
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx, uri)?.name ?: "Folder"
        add(Source(newId("folder"), "folder", editing?.name ?: name, uri.toString(), addedAt = System.currentTimeMillis()))
    }

    // A podcast is found by its name, in its own sheet.
    if (kind == "feed" && editing == null) {
        AddPodcastSheet(onDismiss = onDismiss, onAdded = { id ->
            say("Following ${app.courses.courses.firstOrNull { it.sourceId == id }?.title ?: "the show"}. It is in Podcasts.")
            onDismiss()
        })
        return
    }

    SmoothSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(horizontal = Space.l).padding(bottom = Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            SheetHeader(
                if (editing != null) "Edit ${editing.name}" else if (kind == null) "Add a course" else kindName(kind!!),
                onBack = if (kind != null && !busy && editing == null) ({ kind = null; error = null }) else null,
            )
            error?.let { NoticeCard(it) }
            if (busy) GroupCard {
                ListRow(readingWords(reading?.let { found[it] })) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) }
            }
            val e = editing
            when (kind) {
                null -> GroupCard {
                    kinds.forEach { k ->
                        ListRow(k.title, k.about, icon = k.icon, onClick = { kind = k.id; if (k.id == "folder") folderPicker.launch(null) })
                    }
                }
                "folder" -> if (!busy) PillButton(if (e != null) "Pick the folder again" else "Pick the folder", { folderPicker.launch(null) })
                "gdrive" -> DriveStep(busy, keep = e?.let { { save(it) } }, onFolder = { kind = "folder"; folderPicker.launch(null) }) { id, name ->
                    add(Source(newId("gdrive"), "gdrive", e?.name ?: name, id, addedAt = System.currentTimeMillis()))
                }
                "webdav" -> LoginForm(
                    busy, "Address", "https://nas.local:5006/Courses", userHint = "User name", editing = e, warnPlain = true,
                ) { a, u, p, n -> add(Source(newId("webdav"), "webdav", n ?: nameOf(a), a.trim(), u.trim(), p, System.currentTimeMillis())) }
                "smb" -> LoginForm(
                    busy, "Share", "192.168.1.20/Courses", userHint = "User name (blank for guest)", editing = e,
                ) { a, u, p, n -> add(Source(newId("smb"), "smb", n ?: nameOf(a), a.trim(), u.trim(), p, System.currentTimeMillis())) }
                "hub" -> LoginForm(
                    busy, "Hub address", "192.168.1.20:8787", userHint = null, secretHint = "Pairing code", editing = e,
                ) { a, _, p, n -> add(Source(newId("hub"), "hub", n ?: "PC hub", a.trim(), "", p.trim(), System.currentTimeMillis())) }
                "web" -> LoginForm(busy, "Folder address", "https://example.com/course/", userHint = null, secretHint = null, editing = e) { a, _, _, n ->
                    add(Source(newId("web"), "web", n ?: nameOf(a), a.trim(), addedAt = System.currentTimeMillis()))
                }
                "feed" -> LoginForm(busy, "Feed address", "https://example.com/feed.xml", userHint = null, secretHint = null, editing = e) { a, _, _, n ->
                    add(Source(newId("feed"), "feed", n ?: nameOf(a), a.trim(), addedAt = System.currentTimeMillis()))
                }
                "links" -> {
                    var text by remember { mutableStateOf(e?.uri.orEmpty()) }
                    var name by remember { mutableStateOf(e?.name.orEmpty()) }
                    ObsiField(name, { name = it }, "Course name")
                    ObsiField(text, { text = it }, "Links, one on each line", singleLine = false, minLines = 4)
                    PillButton(if (e != null) "Save" else "Add", {
                        add(Source(newId("links"), "links", name.ifBlank { "Links" }, text.trim(), addedAt = System.currentTimeMillis()))
                    }, enabled = !busy && (text.contains("http") || text.contains("content:") || text.contains("file:")))
                }
            }
        }
    }
}

/** "Reading the courses…", or how many files were found so far. */
private fun readingWords(files: Int?): String = when {
    files == null || files == 0 -> "Reading the courses…"
    files == 1 -> "Reading… 1 file"
    else -> "Reading… $files files"
}

/**
 * A name for a source from its address: the last folder in it. An address with no folder, like a NAS's
 * own address, takes the server's name; a bare number address (192.168.1.5:5005) gives "Shared folder".
 */
internal fun nameOf(address: String): String {
    val a = address.trim().trimEnd('/')
    val rest = a.substringAfter("://", a)
    val host = rest.substringBefore('/').substringAfter('@').substringBefore(':')
    val last = if ('/' in rest) rest.substringAfterLast('/') else ""
    if (last.isNotBlank()) return runCatching { java.net.URLDecoder.decode(last.replace("+", "%2B"), "UTF-8") }.getOrDefault(last)
    return if (host.isBlank() || host.all { it.isDigit() || it == '.' }) "Shared folder" else host
}

@Composable
private fun LoginForm(
    busy: Boolean,
    addressLabel: String,
    addressHint: String,
    userHint: String?,
    secretHint: String? = "Password",
    /** A source being changed: its details fill the form, and a name field shows. */
    editing: Source? = null,
    /** Says so when a password would go to a plain http:// address. */
    warnPlain: Boolean = false,
    onAdd: (address: String, user: String, secret: String, name: String?) -> Unit,
) {
    var address by remember { mutableStateOf(editing?.uri.orEmpty()) }
    var user by remember { mutableStateOf(editing?.user.orEmpty()) }
    var secret by remember { mutableStateOf(editing?.secret.orEmpty()) }
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var showSecret by remember { mutableStateOf(false) }
    if (editing != null) ObsiField(name, { name = it }, "Name")
    ObsiField(address, { address = it }, addressLabel, placeholder = addressHint, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
    if (userHint != null) ObsiField(user, { user = it }, userHint)
    if (secretHint != null) ObsiField(
        secret, { secret = it }, secretHint,
        visualTransformation = if (showSecret) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailing = {
            IconButton(onClick = { showSecret = !showSecret }) {
                Icon(if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showSecret) "Hide" else "Show")
            }
        },
    )
    if (warnPlain && secret.isNotEmpty() && address.trim().startsWith("http://", ignoreCase = true)) {
        NoticeCard("This sends your password without encryption.", tone = NoticeTone.Warning)
    }
    // A password typed on another phone, or before a restore, is locked to that phone: it must be typed again.
    if (editing != null && secretHint != null && editing.secret.isEmpty() && (editing.user.isNotEmpty() || editing.kind == "hub")) {
        NoticeCard("Type the ${secretHint.lowercase()} again. Passwords stay on the phone they were typed on, so a backup does not bring them back.", tone = NoticeTone.Info)
    }
    PillButton(if (editing != null) "Save" else "Add", { onAdd(address, user, secret, name.trim().takeIf { editing != null && it.isNotBlank() }) }, enabled = !busy && address.isNotBlank())
}

/** Google sign-in failed with code 10 in this run: it cannot work in this copy of the app, so it is not offered again. */
private var driveSignInOff = false

/**
 * Google Drive. The easy way first: the Drive app's own offline folder, added as a folder on this phone.
 * Signing in with Google is the second choice, and is hidden once Google says it cannot work in this copy.
 */
@Composable
private fun DriveStep(busy: Boolean, keep: (() -> Unit)?, onFolder: () -> Unit, onPick: (id: String, name: String) -> Unit) {
    var signIn by remember { mutableStateOf(keep != null && !driveSignInOff) }
    if (signIn) { DrivePicker(busy, keep, onOff = { driveSignInOff = true; signIn = false }, onPick = onPick); return }
    NoticeCard("In the Google Drive app, open the course folder's menu and tap Make available offline. Then pick it here as a folder on this phone.", tone = NoticeTone.Info)
    PillButton("Pick a folder on this phone", onFolder, enabled = !busy)
    if (driveSignInOff) Caption(SourceErrors.DRIVE_OFF)
    else PillButton("Sign in with Google", { signIn = true }, enabled = !busy, tone = PillTone.Quiet)
}

/**
 * Sign in with Google, then walk your Drive folders and pick one. Type to find a folder by a few of its letters.
 * [keep], when given, reads the source's own folder again once you are signed in (for a sign-in that ran out).
 * [onOff] runs when Google says sign-in cannot work in this copy of the app.
 */
@Composable
private fun DrivePicker(busy: Boolean, keep: (() -> Unit)? = null, onOff: () -> Unit, onPick: (id: String, name: String) -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    var token by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var path by remember { mutableStateOf(listOf("root" to "My Drive")) }
    var folders by remember { mutableStateOf<List<Drive.File>?>(null) }
    var filter by remember { mutableStateOf("") }
    val client = remember { com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(ctx) }
    val request = remember {
        com.google.android.gms.auth.api.identity.AuthorizationRequest.builder()
            .setRequestedScopes(listOf(com.google.android.gms.common.api.Scope(Drive.SCOPE))).build()
    }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        runCatching { client.getAuthorizationResultFromIntent(res.data) }
            .onSuccess { token = it.accessToken; if (token == null) error = "Google did not sign you in." }
            .onFailure { error = "Google did not sign you in." }
    }
    fun signIn() {
        error = null
        client.authorize(request)
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) consent.launch(IntentSenderRequest.Builder(pi.intentSender).build()) else token = r.accessToken
            }
            .addOnFailureListener { e ->
                // Code 10: sign-in is not set up for this copy. Back to the offline-folder way, with a plain note.
                if ((e as? com.google.android.gms.common.api.ApiException)?.statusCode == 10) onOff() else error = SourceErrors.say(e)
            }
    }
    LaunchedEffect(Unit) { signIn() }
    LaunchedEffect(token, path) {
        val t = token ?: return@LaunchedEffect
        folders = null
        filter = ""
        folders = runCatching { withContext(Dispatchers.IO) { Drive.children(app.courses.http, t, path.last().first).filter { it.folder } } }
            .onFailure { error = SourceErrors.say(it) }.getOrNull().orEmpty()
    }
    error?.let { NoticeCard(it) }
    if (token == null) {
        PillButton("Sign in with Google", { signIn() })
        return
    }
    if (keep != null) PillButton("Read the same folder again", keep, enabled = !busy, tone = PillTone.Quiet)
    // Each folder on the way is a step back to it.
    androidx.compose.foundation.lazy.LazyRow(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        items(path.size) { i ->
            if (i < path.size - 1) RowAction(path[i].second, { path = path.take(i + 1) })
            else Text(path[i].second, Modifier.padding(horizontal = Space.s), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    PillButton(if (keep != null) "Use this folder instead" else "Use this folder", { onPick(path.last().first, if (path.size == 1) "My Drive" else path.last().second) }, enabled = !busy && path.size > 1)
    val list = folders
    if (list == null) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
    else if (list.isEmpty()) Caption("No folders in here.")
    else {
        if (list.size > 6) SearchField(filter, { filter = it }, "Find a folder")
        val shown = if (filter.isBlank()) list.sortedWith(compareBy(Layout.natural) { it.name })
        else list.mapNotNull { f -> Omni.fuzzy(f.name, filter.trim())?.let { f to it.score } }.sortedByDescending { it.second }.map { it.first }
        if (shown.isEmpty()) Caption("No folder here matches.")
        else GroupCard {
            shown.forEach { f -> ListRow(f.name, icon = Icons.Rounded.Folder, onClick = { path = path + (f.id to f.name) }) }
        }
    }
}

private fun kindIcon(id: String): ImageVector = kinds.firstOrNull { it.id == id }?.icon ?: Icons.Rounded.Folder

/** Your sources: tap one to set how it is shown; hold it, or its menu, to read it again, change it, or take it off. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SourcesScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val data by app.courses.state.collectAsState()
    val scanning by app.courses.scanning.collectAsState()
    val errors by app.courses.errors.collectAsState()
    val found by app.courses.found.collectAsState()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Source?>(null) }
    var removing by remember { mutableStateOf<Source?>(null) }
    fun say(t: String) = android.widget.Toast.makeText(ctx, t, android.widget.Toast.LENGTH_SHORT).show()
    // Errors stay on the row, so a toast says only what went well.
    fun read(s: Source) = app.rescan(s.id) { msg -> if (s.id !in app.courses.errors.value) say(msg) }
    // A folder on the phone picked again (the phone took the app's access away): same source, same progress.
    var repick by remember { mutableStateOf<Source?>(null) }
    val folderAgain = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val s = repick ?: return@rememberLauncherForActivityResult
        repick = null
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        app.courses.editSource(s.id) { it.copy(uri = uri.toString()) }
        read(s)
    }
    fun pickAgain(s: Source) { repick = s; folderAgain.launch(null) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.gutter, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
            Text("Sources", Modifier.weight(1f).padding(start = Space.l), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            RoundIconButton(Icons.Rounded.Add, "Add a course", onClick = { adding = true })
        }
        if (data.sources.isEmpty()) {
            EmptyState(Icons.Rounded.Folder, "No sources yet", "A folder, a share or a feed with your lessons.", action = "Add a course", onAction = { adding = true })
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                GroupCard(Modifier.padding(horizontal = Space.gutter, vertical = Space.s)) {
                    data.sources.forEach { s ->
                        val courses = data.courses.filter { it.sourceId == s.id }
                        val laidOut = s.kind !in setOf("hub", "links", "feed")
                        val err = errors[s.id]
                        val lost = err == SourceErrors.LOST_FOLDER && s.kind == "folder"
                        var menu by remember(s.id) { mutableStateOf(false) }
                        val facts = kindName(s.kind) + " · " + courses.size + (if (courses.size == 1) " course" else " courses") +
                            " · " + courses.sumOf { it.lessons.size } + " lessons"
                        Box(
                            Modifier.fillMaxWidth().combinedClickable(
                                onClick = { if (laidOut) SetupNav.open(s.id) else editing = s },
                                onLongClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); menu = true },
                            ),
                        ) {
                            ListRow(
                                s.name,
                                // Reading it shows as a ring round its menu (below), so the line keeps saying what it is.
                                when {
                                    err != null && s.id !in scanning -> err
                                    else -> facts + (app.courses.lastRead(s.id).takeIf { it > 0 }?.let { " · read " + readWhen(it).replaceFirstChar { c -> c.lowercase() } } ?: "")
                                },
                                icon = kindIcon(s.kind),
                                subtitleColor = if (err != null && s.id !in scanning) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified,
                            ) {
                                if (err != null && s.id !in scanning) RowAction(if (lost) "Pick again" else "Try again", { if (lost) pickAgain(s) else read(s) })
                                Box {
                                    val readingNow = s.id in scanning
                                    StateRing(
                                        visible = readingNow, progress = null,
                                    ) {
                                        IconButton(modifier = Modifier.semantics { if (readingNow) stateDescription = readingWords(found[s.id]) }, onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Choices for ${s.name}") }
                                    }
                                    DrawerMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        SourceMenuRow("Read again", Icons.Rounded.Refresh, enabled = s.id !in scanning) { menu = false; read(s) }
                                        if (s.kind == "folder") SourceMenuRow("Pick the folder again", Icons.Rounded.Folder) { menu = false; pickAgain(s) }
                                        SourceMenuRow("Edit", Icons.Rounded.Edit) { menu = false; editing = s }
                                        if (laidOut) SourceMenuRow("Change how it is shown", Icons.Rounded.Tune) { menu = false; SetupNav.open(s.id) }
                                        val hidden = courses.filter { it.hidden }
                                        if (hidden.isNotEmpty()) SourceMenuRow("Show ${hidden.size} hidden course" + if (hidden.size == 1) "" else "s", Icons.Rounded.Visibility) {
                                            menu = false; hidden.forEach { c -> app.courses.editCourse(c.id) { it.copy(hidden = false) } }
                                        }
                                        SourceMenuRow("Remove", Icons.Rounded.DeleteOutline) { menu = false; removing = s }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding) AddSourceSheet(onDismiss = { adding = false })
    editing?.let { s -> AddSourceSheet(onDismiss = { editing = null }, editing = s) }
    removing?.let { s ->
        SmoothSheet(onDismissRequest = { removing = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            ConfirmStep(
                "Remove ${s.name}?",
                "Its courses leave ObsiLearn, and their progress notes go to the vault's trash, where you can get them back. " +
                    "Your files stay where they are. Your highlights stay in the app and in your vault.",
                yesLabel = "Remove ${s.name}",
                onBack = { removing = null },
            ) { app.courses.removeSource(s.id); removing = null }
        }
    }
}

@Composable
private fun SourceMenuRow(text: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) =
    MenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick, enabled = enabled)
