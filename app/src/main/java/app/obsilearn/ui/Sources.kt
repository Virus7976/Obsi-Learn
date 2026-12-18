package app.obsilearn.ui

import app.obsi.core.ui.DrawerMenu
import app.obsi.core.ui.MenuItem
import app.obsi.core.data.Omni
import app.obsi.core.data.readWhen
import app.obsi.core.data.HttpWords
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    Kind("gdrive", "Google Drive", "Sign in with Google and pick a folder", Icons.Rounded.Cloud),
    Kind("webdav", "NAS or cloud (WebDAV)", "Synology, QNAP, Nextcloud, ownCloud, pCloud, Koofr and more", Icons.Rounded.Storage),
    Kind("smb", "Windows or NAS share", "A shared folder on your Wi-Fi (SMB)", Icons.Rounded.Dns),
    Kind("hub", "Imperium PC hub", "The desktop hub on your PC", Icons.Rounded.Computer),
    Kind("web", "Web folder", "A web page that lists the files", Icons.Rounded.Language),
    Kind("feed", "Podcast or feed", "An RSS or Atom feed with audio or video", Icons.Rounded.Podcasts),
    Kind("links", "Video links", "Paste links to video or audio files", Icons.Rounded.Link),
)

fun kindName(id: String) = kinds.firstOrNull { it.id == id }?.title ?: id

/**
 * "Add a course": pick where the videos are, then fill in what that place needs.
 * With [editing], the same forms change a source you have: its address, sign-in or name. Its id stays,
 * so its courses keep their progress.
 */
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

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (kind != null && !busy && editing == null) IconButton(onClick = { kind = null; error = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text(
                    if (editing != null) "Edit ${editing.name}" else if (kind == null) "Add a course" else kindName(kind!!),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(readingWords(reading?.let { found[it] }))
            }
            val e = editing
            when (kind) {
                null -> kinds.forEach { k ->
                    Surface(
                        onClick = { kind = k.id; if (k.id == "folder") folderPicker.launch(null) },
                        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(k.icon, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(k.title, style = MaterialTheme.typography.titleSmall)
                                Text(k.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                "folder" -> if (!busy) TextButton(onClick = { folderPicker.launch(null) }) { Text(if (e != null) "Pick the folder again" else "Pick the folder") }
                "gdrive" -> DrivePicker(busy, keep = e?.let { { save(it) } }) { id, name -> add(Source(newId("gdrive"), "gdrive", e?.name ?: name, id, addedAt = System.currentTimeMillis())) }
                "webdav" -> LoginForm(
                    busy, "Address", "https://nas.local:5006/Courses", userHint = "User name", editing = e,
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
                    OutlinedTextField(name, { name = it }, label = { Text("Course name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        text, { text = it }, label = { Text("Links, one on each line") }, minLines = 4,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    )
                    Button(onClick = {
                        add(Source(newId("links"), "links", name.ifBlank { "Links" }, text.trim(), addedAt = System.currentTimeMillis()))
                    }, enabled = !busy && text.contains("http")) { Text(if (e != null) "Save" else "Add") }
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
    onAdd: (address: String, user: String, secret: String, name: String?) -> Unit,
) {
    var address by remember { mutableStateOf(editing?.uri.orEmpty()) }
    var user by remember { mutableStateOf(editing?.user.orEmpty()) }
    var secret by remember { mutableStateOf(editing?.secret.orEmpty()) }
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var showSecret by remember { mutableStateOf(false) }
    if (editing != null) OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(
        address, { address = it }, label = { Text(addressLabel) }, placeholder = { Text(addressHint) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
    )
    if (userHint != null) OutlinedTextField(user, { user = it }, label = { Text(userHint) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    if (secretHint != null) OutlinedTextField(
        secret, { secret = it }, label = { Text(secretHint) }, singleLine = true,
        visualTransformation = if (showSecret) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { showSecret = !showSecret }) {
                Icon(if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showSecret) "Hide" else "Show")
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = { onAdd(address, user, secret, name.trim().takeIf { editing != null && it.isNotBlank() }) }, enabled = !busy && address.isNotBlank()) {
        Text(if (editing != null) "Save" else "Add")
    }
}

/**
 * Sign in with Google, then walk your Drive folders and pick one. Type to find a folder by a few of its letters.
 * [keep], when given, reads the source's own folder again once you are signed in (for a sign-in that ran out).
 */
@Composable
private fun DrivePicker(busy: Boolean, keep: (() -> Unit)? = null, onPick: (id: String, name: String) -> Unit) {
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
            .addOnFailureListener { e -> error = SourceErrors.say(e) }
    }
    LaunchedEffect(Unit) { signIn() }
    LaunchedEffect(token, path) {
        val t = token ?: return@LaunchedEffect
        folders = null
        filter = ""
        folders = runCatching { withContext(Dispatchers.IO) { Drive.children(app.courses.http, t, path.last().first).filter { it.folder } } }
            .onFailure { error = SourceErrors.say(it) }.getOrNull().orEmpty()
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    if (token == null) {
        Button(onClick = { signIn() }) { Text("Sign in with Google") }
        return
    }
    if (keep != null) Button(onClick = keep, enabled = !busy) { Text("Read the same folder again") }
    // Each folder on the way is a step back to it.
    androidx.compose.foundation.lazy.LazyRow(verticalAlignment = Alignment.CenterVertically) {
        items(path.size) { i ->
            TextButton(onClick = { path = path.take(i + 1) }, enabled = i < path.size - 1) {
                Text(path[i].second, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (i < path.size - 1) Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Button(onClick = { onPick(path.last().first, if (path.size == 1) "My Drive" else path.last().second) }, enabled = !busy && path.size > 1) {
        Text(if (keep != null) "Use this folder instead" else "Use this folder")
    }
    val list = folders
    if (list == null) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
    else if (list.isEmpty()) Text("No folders in here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    else {
        if (list.size > 6) OutlinedTextField(
            filter, { filter = it }, placeholder = { Text("Find a folder") }, singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth(),
        )
        val shown = if (filter.isBlank()) list.sortedWith(compareBy(Layout.natural) { it.name })
        else list.mapNotNull { f -> Omni.fuzzy(f.name, filter.trim())?.let { f to it.score } }.sortedByDescending { it.second }.map { it.first }
        if (shown.isEmpty()) Text("No folder here matches.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        shown.forEach { f ->
            Surface(onClick = { path = path + (f.id to f.name) }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Folder, null)
                    Spacer(Modifier.width(12.dp))
                    Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Your sources: tap one to set how it is shown; its menu reads it again, changes it, or takes it off. */
@Composable
fun SourcesScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val data by app.courses.state.collectAsState()
    val scanning by app.courses.scanning.collectAsState()
    val errors by app.courses.errors.collectAsState()
    val found by app.courses.found.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Source?>(null) }
    var removing by remember { mutableStateOf<Source?>(null) }
    fun say(t: String) = android.widget.Toast.makeText(ctx, t, android.widget.Toast.LENGTH_SHORT).show()
    // Errors stay on the card, so a toast says only what went well.
    fun read(s: Source) = app.rescan(s.id) { msg -> if (s.id !in app.courses.errors.value) say(msg) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text("Sources", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, "Add a course") }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (data.sources.isEmpty()) item { Text("No sources yet. Tap + to add a course.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(data.sources, key = { it.id }) { s ->
                val courses = data.courses.filter { it.sourceId == s.id }
                val laidOut = s.kind !in setOf("hub", "links", "feed")
                var menu by remember { mutableStateOf(false) }
                Surface(
                    onClick = { if (laidOut) SetupNav.open(s.id) else editing = s },
                    shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(start = 16.dp, top = 6.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(s.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                kindName(s.kind) + " · " + courses.size + (if (courses.size == 1) " course" else " courses") +
                                    " · " + courses.sumOf { it.lessons.size } + " lessons",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val err = errors[s.id]
                            when {
                                s.id in scanning -> Text(readingWords(found[s.id]), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                err != null -> {
                                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    TextButton(onClick = { read(s) }, contentPadding = PaddingValues(0.dp)) { Text("Try again") }
                                }
                                else -> app.courses.lastRead(s.id).takeIf { it > 0 }?.let { at ->
                                    Text("Read " + readWhen(at).replaceFirstChar { it.lowercase() }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                            DrawerMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                SourceMenuRow("Read again", Icons.Rounded.Refresh, enabled = s.id !in scanning) { menu = false; read(s) }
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
    if (adding) AddSourceSheet(onDismiss = { adding = false })
    editing?.let { s -> AddSourceSheet(onDismiss = { editing = null }, editing = s) }
    removing?.let { s ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${s.name}?") },
            text = { Text("Its courses leave ObsiLearn, and their progress notes go to the vault's trash, where you can get them back. Your files stay where they are. Your highlights stay in the app and in your vault.") },
            confirmButton = { TextButton(onClick = { app.courses.removeSource(s.id); removing = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Keep") } },
        )
    }
}

@Composable
private fun SourceMenuRow(text: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) =
    MenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick, enabled = enabled)
