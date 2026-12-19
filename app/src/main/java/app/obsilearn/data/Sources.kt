package app.obsilearn.data

import app.obsi.core.data.JsonFileStore
import app.obsi.core.data.storeJson
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit

@Serializable
data class CourseData(val sources: List<Source> = emptyList(), val courses: List<Course> = emptyList())

class SourceException(message: String) : Exception(message)

/** Turns what went wrong while reading a source into words a person can act on. */
object SourceErrors {
    const val WEBDAV_OFF = "The NAS answered, but not as WebDAV. WebDAV may be off, or this is the address of its web page. " +
        "Turn WebDAV on (QNAP: Control Panel, then Network & File Services, then WebDAV. Synology: Package Center, then WebDAV Server), " +
        "or use the shared-folder (SMB) form: smb://192.168.1.10/share/folder"

    /**
     * Tidies an address the way people type it: backslash paths (\\NAS\share) become smb://, a share
     * address with %20 gets its real spaces back, and a web address gets %20 for its spaces.
     */
    fun cleanAddress(s: Source): Source {
        if (s.kind != "webdav" && s.kind != "smb") return s
        var u = s.uri.trim().trim('"', '\'', '<', '>')
        if (u.startsWith("\\\\") || (u.contains('\\') && !u.contains("://"))) u = "smb://" + u.replace('\\', '/').trimStart('/')
        u = u.replace('\\', '/')
        if (u.startsWith("smb://", true) || (s.kind == "smb" && !u.startsWith("http", true))) {
            u = Uri.decode(u)
            if (!u.startsWith("smb://", true)) u = "smb://" + u.trimStart('/')
        } else if (u.startsWith("http", true)) {
            u = u.replace(" ", "%20")
        } else if (s.kind == "webdav" && Regex("""^[\w.-]+(:\d+)?/""").containsMatchIn(u)) {
            u = "http://" + u.replace(" ", "%20")
        }
        return s.copy(uri = u)
    }

    /** The same folder as an SMB share: for a NAS whose WebDAV is off. The web port is dropped. */
    fun smbFor(s: Source): Source? {
        val u = Uri.parse(s.uri)
        val host = u.host ?: return null
        val path = Uri.decode(u.encodedPath.orEmpty()).trim('/')
        if (path.isBlank()) return null
        return s.copy(kind = "smb", id = s.id.replaceFirst("webdav", "smb"), uri = "smb://$host/$path")
    }

    /** True when a failure looks like a server that does not speak WebDAV at that address. */
    fun notWebDav(e: Throwable?): Boolean = e is SourceException && e.message == WEBDAV_OFF

    /** A WebDAV or SMB source whose address belongs to the other kind, switched to that kind. */
    fun kindFor(s: Source): Source {
        val u = s.uri.trim().lowercase()
        return when {
            s.kind == "webdav" && (u.startsWith("smb://") || u.startsWith("\\\\")) -> s.copy(kind = "smb", id = s.id.replaceFirst("webdav", "smb"))
            s.kind == "smb" && (u.startsWith("http://") || u.startsWith("https://")) -> s.copy(kind = "webdav", id = s.id.replaceFirst("smb", "webdav"))
            else -> s
        }
    }

    /** The http address to try, when an https one failed because the server speaks plain http. */
    fun plainHttpFor(uri: String, e: Throwable?): String? {
        if (e == null || !uri.startsWith("https://", true)) return null
        val ssl = generateSequence(e) { it.cause }.any { it is javax.net.ssl.SSLException }
        val text = generateSequence(e) { it.cause }.mapNotNull { it.message }.joinToString(" ").lowercase()
        val plain = "tls packet header" in text || "plaintext" in text || "unrecognized ssl message" in text || "wrong version number" in text
        // A plain http port often says nothing at all to an https hello, so the read times out.
        val silent = generateSequence(e) { it.cause }.any { it is java.net.SocketTimeoutException }
        return if ((ssl && plain) || silent) "http://" + uri.substring("https://".length) else null
    }

    /** The phone's network now: any network at all, and one at home (Wi-Fi or a cable), where a home server is. */
    class Net(val online: Boolean, val local: Boolean)

    /** Asks the phone about its network. Set by the app; null in tests, and then nothing is assumed. */
    @Volatile var network: (() -> Net)? = null

    /** A folder on the phone the app may no longer read. Sources has "Pick the folder again" for it. */
    const val LOST_FOLDER = "ObsiLearn lost access to this folder. In Sources, hold it and tap Pick the folder again."

    const val AWAY = "You're away from the server. Save lessons for offline first."
    const val NO_INTERNET = "No internet. Save lessons for offline first."

    private val privateHost = Regex("""^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|127\.|169\.254\.)|\.local$|\.lan$|\.home$|^[^.]+$""")

    /** A server in the home: a share, or a NAS or PC hub at a home address. Only reached on its own Wi-Fi. */
    fun isLan(s: Source?): Boolean {
        s ?: return false
        if (s.kind == "smb") return true
        if (s.kind != "webdav" && s.kind != "hub") return false
        val u = s.uri.trim().let { if (it.contains("://")) it else "http://$it" }
        val host = runCatching { java.net.URI(u.replace(" ", "%20")).host }.getOrNull()?.lowercase() ?: return false
        return privateHost.containsMatchIn(host)
    }

    /** A source that lives on the phone needs no network. */
    private fun onPhone(s: Source?) = s != null && (s.kind == "folder" || s.uri.startsWith("content:") || s.uri.startsWith("file:"))

    /** True when the failure is about reaching a server, not about the file itself. */
    fun unreachable(e: Throwable): Boolean = generateSequence(e) { it.cause }.any {
        it is java.net.UnknownHostException || it is java.net.ConnectException || it is java.net.SocketTimeoutException ||
            it is java.net.NoRouteToHostException || it is java.net.SocketException || it is java.io.InterruptedIOException
    }

    /**
     * The words when the real problem is the network: no network at all, or a home server while the phone
     * is away from home (on mobile data). Null when the network is not the problem.
     */
    fun awayWords(e: Throwable, net: Net, source: Source?): String? {
        if (onPhone(source)) return null
        if (!net.online) return if (source == null || isLan(source)) AWAY else NO_INTERNET
        if (isLan(source) && !net.local && unreachable(e)) return AWAY
        return null
    }

    /** What went wrong, in words a person can act on. [source] is where it was read from, when known. */
    fun say(e: Throwable, source: Source? = null): String {
        if (e is SourceException) return e.message ?: "Could not read it."
        network?.let { n -> runCatching { n() }.getOrNull()?.let { awayWords(e, it, source)?.let { w -> return w } } }
        val chain = generateSequence(e) { it.cause }.toList()
        // Google sign-in: say what happened, not a status number.
        chain.firstNotNullOfOrNull { it as? com.google.android.gms.common.api.ApiException }?.let { return drive(it.statusCode) }
        val text = chain.mapNotNull { it.message }.joinToString(" ").lowercase()
        // The phone took back the right to read a picked folder (a restore, cleared data, the folder moved).
        if (chain.any { it is SecurityException } && (source == null || onPhone(source))) return LOST_FOLDER
        return when {
            chain.any { it is java.net.UnknownHostException } -> "That address was not found. Check it for typing mistakes."
            chain.any { it is java.net.ConnectException } -> "Nothing answered at that address. Check the address and port, and that the phone is on the same Wi-Fi as the server."
            chain.any { it is java.net.SocketTimeoutException } -> "The server took too long to answer. Check that it is on, and that the phone is on the same Wi-Fi."
            "trust anchor" in text || "certpath" in text || chain.any { it is java.security.cert.CertificateException } ->
                "The server's https certificate is not trusted. Home servers often make their own. Try the same address with http:// instead."
            "cleartext" in text -> "This copy of ObsiLearn cannot use http. Use https, or update the app."
            chain.any { it is javax.net.ssl.SSLException } -> "Could not make a secure (https) link to the server. Try the same address with http:// instead."
            chain.any { it is jcifs.smb.SmbAuthException } -> "The share did not take that user name and password."
            chain.any { it is java.io.FileNotFoundException } || "cannot find the file" in text || "not found" in text ->
                "That file or folder is not there any more. It may have been moved or renamed. Scan the source again in Sources."
            else -> e.message ?: "Could not read it."
        }
    }

    /** What a refresh says when some sources could not be read: each by name, with why. Null when all were read. */
    fun refreshFailed(failed: List<Pair<String, String>>): String? = when {
        failed.isEmpty() -> null
        failed.size == 1 -> "Could not read ${failed[0].first}. ${failed[0].second}"
        // The same reason for all, like no network: say it once.
        failed.map { it.second }.distinct().size == 1 -> "Could not read ${failed.joinToString(", ") { it.first }}. ${failed[0].second}"
        else -> "Could not read " + failed.joinToString(" ") { (name, why) -> "$name: ${why.trimEnd('.')}." }
    }

    /** A web server's answer code, in words: the same words as every Obsi app. */
    fun http(code: Int, who: String = "The server"): String = app.obsi.core.data.HttpWords.say(code, who)

    /** Google sign-in cannot work in this copy of the app (Google's code 10). */
    const val DRIVE_OFF = "Google sign-in does not work in this version of ObsiLearn. Use the Drive app instead: make the course folder available offline, then add it here as a folder on this phone."

    /** Google's sign-in status, in words. */
    fun drive(status: Int): String = when (status) {
        10 -> DRIVE_OFF
        7 -> "No internet. Connect, then try again."
        12501, 16 -> "Sign-in was closed before it finished. Try again and pick your account."
        8, 13 -> "Google had a problem. Try again in a minute."
        else -> "Google did not sign you in (code $status). Try again."
    }
}

/** Your sources and the courses found in them. Scanning a source again keeps your progress, by lesson id. */
class CourseStore(private val context: Context) : JsonFileStore<CourseData>(File(context.filesDir, "courses.json")) {
    /**
     * Empty at first, then filled once the file is read off the main thread, so many courses never hold up
     * the app's start. Every change waits for the read, so an empty list can never be written over the file.
     */
    private val _state = MutableStateFlow(CourseData())
    val state: StateFlow<CourseData> = _state.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    /** True once the courses file has been read. A link to a lesson waits for it. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private val loadLatch = java.util.concurrent.CountDownLatch(1)

    init {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            try {
                readOrNull()?.let { _state.value = it }
            } finally {
                _loaded.value = true
                loadLatch.countDown()
            }
        }
    }

    /** Waits until the file has been read. Blocks: every change calls it before it changes anything. */
    fun waitRead() { loadLatch.await() }

    /** Waits until the file has been read, without blocking a thread. */
    suspend fun awaitLoaded() { _loaded.first { it } }

    private val _scanning = MutableStateFlow<Set<String>>(emptySet())
    /** Source ids being read right now. */
    val scanning: StateFlow<Set<String>> = _scanning.asStateFlow()

    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    /** What went wrong the last time each source was read, in words. Gone once it reads well again. */
    val errors: StateFlow<Map<String, String>> = _errors.asStateFlow()

    private val _found = MutableStateFlow<Map<String, Int>>(emptyMap())
    /** How many files each source being read has shown so far, for "Reading… 240 files". */
    val found: StateFlow<Map<String, Int>> = _found.asStateFlow()
    internal fun foundOne(sourceId: String) { _found.update { it + (sourceId to (it[sourceId] ?: 0) + 1) } }

    /** When a source was last read well: its newest course's read time. 0 when it has none. */
    fun lastRead(sourceId: String): Long = _state.value.courses.filter { it.sourceId == sourceId }.maxOfOrNull { it.scannedAt } ?: 0L

    /** A feed's ETag and Last-Modified from its last read, so an unchanged feed is not downloaded again. */
    private val feedTags = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()

    // Each source's password or sign-in is locked in the file, and opened again on reading.
    override fun encode(value: CourseData) = storeJson.encodeToString(
        CourseData.serializer(), value.copy(sources = value.sources.map { it.copy(secret = app.obsi.core.data.Secrets.seal(it.secret)) }),
    )
    override fun decode(text: String) = storeJson.decodeFromString(CourseData.serializer(), text)
        .let { d -> d.copy(sources = d.sources.map { it.copy(secret = app.obsi.core.data.Secrets.open(it.secret)) }) }

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val courses: List<Course> get() = _state.value.courses.filter { !it.hidden }.sortedBy { it.order }
    fun source(id: String): Source? = _state.value.sources.firstOrNull { it.id == id }
    fun course(id: String): Course? = _state.value.courses.firstOrNull { it.id == id }

    /** The course and module a lesson is in. */
    fun find(lessonId: String): Triple<Course, Module, Lesson>? {
        for (c in _state.value.courses) for (m in c.modules) for (l in m.lessons) if (l.id == lessonId) return Triple(c, m, l)
        return null
    }

    fun addSource(s: Source) {
        waitRead()
        _state.update { it.copy(sources = it.sources.filterNot { o -> o.id == s.id } + s) }
        persist(_state.value)
    }

    /** Called with the lesson ids of a source you removed, so the app can take them out of the library. */
    var onRemoved: ((Set<String>) -> Unit)? = null

    /** Called with the courses of a source you removed (a podcast you unfollowed), so their notes can go too. */
    var onCoursesRemoved: ((List<Course>) -> Unit)? = null

    fun removeSource(id: String) {
        waitRead()
        val removed = _state.value.courses.filter { it.sourceId == id }
        if (removed.isNotEmpty()) onCoursesRemoved?.invoke(removed)
        val gone = removed.flatMapTo(HashSet()) { c -> c.lessons.map { it.id } }
        _state.update { d -> d.copy(sources = d.sources.filterNot { it.id == id }, courses = d.courses.filterNot { it.sourceId == id }) }
        persist(_state.value)
        if (gone.isNotEmpty()) onRemoved?.invoke(gone)
    }

    fun editCourse(id: String, block: (Course) -> Course) {
        waitRead()
        _state.update { d -> d.copy(courses = d.courses.map { if (it.id == id) block(it) else it }) }
        persist(_state.value)
    }

    /** Many courses changed at once, with one write. */
    fun editCourses(ids: Set<String>, block: (Course) -> Course) {
        if (ids.isEmpty()) return
        waitRead()
        _state.update { d -> d.copy(courses = d.courses.map { if (it.id in ids) block(it) else it }) }
        persist(_state.value)
    }

    /** Gives a course your own name. It stays through every read of the source. */
    fun rename(id: String, title: String) {
        waitRead()
        val c = course(id) ?: return
        val t = title.trim().ifBlank { return }
        _state.update { d ->
            d.copy(
                sources = d.sources.map { if (it.id == c.sourceId) it.copy(titles = it.titles + (id to t)) else it },
                courses = d.courses.map { if (it.id == id) it.copy(title = t) else it },
            )
        }
        persist(_state.value)
    }

    fun editSource(id: String, block: (Source) -> Source) {
        waitRead()
        _state.update { d -> d.copy(sources = d.sources.map { if (it.id == id) block(it) else it }) }
        persist(_state.value)
    }

    /** Reads the source again. Courses keep their hidden flag and order. Returns how many courses it found. */
    suspend fun scan(sourceId: String): Int = withContext(Dispatchers.IO) {
        waitRead()
        val s = source(sourceId) ?: return@withContext 0
        _scanning.update { it + sourceId }
        _found.update { it - sourceId }
        try {
            val found = when (s.kind) {
                "hub" -> Hub.courses(this@CourseStore, s)
                "links" -> listOf(linksCourse(s))
                "feed" -> {
                    val old = course(Layout.id(s.id, ""))
                    // Not changed since the last read: keep the show as it is, read now.
                    val fresh = Feed.course(http, s, if (old != null) feedTags[s.id] else null) { feedTags[s.id] = it }
                    listOf(fresh?.let { keepOldEpisodes(it) } ?: old!!.copy(scannedAt = System.currentTimeMillis()))
                }
                else -> entries(s).also { lastEntries[sourceId] = it }.let { Layout.courses(s, it) }
            }
            put(sourceId, found)
            _errors.update { it - sourceId }
            found.size
        } catch (e: Throwable) {
            if (e !is kotlinx.coroutines.CancellationException) _errors.update { it + (sourceId to SourceErrors.say(e, s)) }
            throw e
        } finally {
            _scanning.update { it - sourceId }
            _found.update { it - sourceId }
        }
    }

    /** Puts what a read found in place of the source's courses. Courses keep their hidden flag and order. */
    private fun put(sourceId: String, found: List<Course>) {
        waitRead()
        _state.update { d ->
            val old = d.courses.associateBy { it.id }
            val kept = d.courses.filter { it.sourceId != sourceId }
            // Your own name for a course wins over the folder's, for every kind of source.
            val titles = d.sources.firstOrNull { it.id == sourceId }?.titles.orEmpty()
            val next = found.mapIndexed { i, f ->
                val c = titles[f.id]?.takeIf { it.isNotBlank() }?.let { f.copy(title = it) } ?: f
                old[c.id]?.let { o -> c.copy(hidden = o.hidden, order = o.order, folder = o.folder) }
                    ?: c.copy(order = (kept.maxOfOrNull { it.order } ?: 0) + 1 + i)
            }
            d.copy(courses = kept + next)
        }
        persist(_state.value)
    }

    /**
     * Lays the source out again with its new choices, from the files read last time, without reading
     * them again. Null when those files are not known (then read the source).
     */
    fun relayout(sourceId: String): Int? {
        val s = source(sourceId) ?: return null
        if (s.kind in setOf("hub", "links", "feed")) return null
        val entries = lastEntries[sourceId] ?: return null
        val found = Layout.courses(s, entries)
        put(sourceId, found)
        return found.size
    }

    /**
     * Many feeds list only their newest episodes, and a bad connection can return a page with none.
     * Episodes that are no longer in the feed stay, so their place and done mark stay too.
     */
    private fun keepOldEpisodes(found: Course): Course {
        val old = course(found.id) ?: return found
        // Episodes known before keep their ids, so nothing you did with them is lost and none shows twice.
        val fresh = found.copy(modules = found.modules.map { m -> m.copy(lessons = Feed.keepIds(old.lessons, m.lessons)) })
        val now = fresh.lessons
        if (now.isEmpty() && old.lessons.isNotEmpty()) throw SourceException("The feed came back empty. Try again later.")
        val ids = now.mapTo(HashSet()) { it.id }
        val left = old.lessons.filter { it.id !in ids }
        if (left.isEmpty()) return fresh
        // The feed is oldest first, and the ones that left it are older still.
        return fresh.copy(modules = fresh.modules.mapIndexed { i, m -> if (i == 0) m.copy(lessons = left + m.lessons) else m })
    }

    /** The files of each source from its last scan, so the setup can show a choice at once, without reading again. */
    private val lastEntries = java.util.concurrent.ConcurrentHashMap<String, List<Entry>>()

    /** What the courses would look like with [s]'s choices. Null when the files are not known yet. */
    fun preview(s: Source): List<Course>? = when (s.kind) {
        "hub", "links", "feed" -> null
        else -> lastEntries[s.id]?.let { Layout.courses(s, it) }
    }

    /** Whether the source has folders under its courses, so module choices mean something. */
    fun depth(sourceId: String): Int = lastEntries[sourceId]?.filter { Layout.isMedia(it) }?.maxOfOrNull { it.folders.size } ?: 0

    /**
     * Reads every source again, four at a time. [skip] leaves some out (a home server while you are away).
     * Returns the sources that failed, each with what went wrong.
     */
    suspend fun scanAll(skip: (Source) -> Boolean = { false }): List<Pair<Source, Throwable>> = kotlinx.coroutines.coroutineScope {
        val gate = kotlinx.coroutines.sync.Semaphore(4)
        _state.value.sources.filterNot(skip).map { s ->
            async { gate.withPermit { runCatching { scan(s.id) }.exceptionOrNull()?.let { s to it } } }
        }.mapNotNull { it.await() }
    }

    // ---------- listing ----------

    fun entries(s: Source): List<Entry> = when (s.kind) {
        "folder" -> folderEntries(Uri.parse(s.uri)) { foundOne(s.id) }
        "webdav" -> WebDav.list(http, s) { foundOne(s.id) }
        "smb" -> Smb.list(s) { foundOne(s.id) }
        "web" -> WebFolder.list(http, s) { foundOne(s.id) }
        "gdrive" -> Drive.list(context, http, s) { foundOne(s.id) }
        else -> emptyList()
    }

    private fun folderEntries(tree: Uri, onFile: () -> Unit = {}): List<Entry> {
        val out = ArrayList<Entry>()
        val cr = context.contentResolver
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
        )
        fun walk(docId: String, path: List<String>, depth: Int) {
            if (depth > 8) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            cr.query(children, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    if (name.startsWith(".")) continue
                    val mime = c.getString(2).orEmpty()
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) walk(id, path + name, depth + 1)
                    else { out += Entry(path + name, DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(), if (c.isNull(3)) 0L else c.getLong(3)); onFile() }
                }
            } ?: throw SourceException("The phone no longer lets ObsiLearn read that folder. Pick it again.")
        }
        walk(DocumentsContract.getTreeDocumentId(tree), emptyList(), 0)
        return out
    }

    private fun linksCourse(s: Source): Course {
        val lessons = s.uri.lines().map { it.trim() }.filter { it.startsWith("http", true) || it.startsWith("content:") || it.startsWith("file:") }.map { link ->
            // A file from the phone has its real name in its file app; its address often has only a number.
            val shown = if (link.startsWith("content:")) runCatching {
                context.contentResolver.query(Uri.parse(link), arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() else null
            val raw = Uri.parse(link).lastPathSegment.orEmpty()
            // A copy kept in the app is named "<8 letters>-<real name>".
            val name = shown?.takeIf { it.isNotBlank() } ?: (if (link.startsWith("file:")) raw.substringAfter('-') else raw).ifBlank { link }
            val ext = name.substringAfterLast('.', "").lowercase()
            Lesson(
                id = Layout.id(s.id, link), title = Layout.title(name.substringBeforeLast('.')), media = link,
                kind = if (ext in Layout.audioExt) "audio" else "video", file = name,
            )
        }
        return Course(Layout.id(s.id, ""), s.id, s.name, listOf(Module(Layout.id(s.id, "m"), "Lessons", lessons)), "", System.currentTimeMillis())
    }

    // ---------- reading files ----------

    /** The address the player streams from, and the headers it must send. */
    fun playable(sourceId: String, uri: String): Pair<String, Map<String, String>> {
        val s = source(sourceId) ?: return uri to emptyMap()
        return when (s.kind) {
            "hub" -> Hub.url(s, uri) to emptyMap()
            "webdav" -> uri to (if (s.user.isNotBlank()) mapOf("Authorization" to Credentials.basic(s.user, s.secret, Charsets.UTF_8)) else emptyMap())
            // A Google token lasts an hour. Each play asks for one, and Google hands back the same one while it is good.
            "gdrive" -> Drive.url(uri) to mapOf("Authorization" to "Bearer " + Drive.token(context))
            else -> uri to emptyMap()
        }
    }

    /** Opens any file of a source to read it. */
    fun open(sourceId: String, uri: String): InputStream {
        if (uri.startsWith("content:") || uri.startsWith("file:")) {
            return context.contentResolver.openInputStream(Uri.parse(uri)) ?: throw SourceException("Could not open the file.")
        }
        if (uri.startsWith("smb:", true)) return Smb.file(source(sourceId) ?: sourceFor(uri) ?: Source("", "smb", "", uri), uri).inputStream
        val (url, headers) = playable(sourceId, uri)
        val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        val r = http.newCall(req).execute()
        if (!r.isSuccessful) { r.close(); throw SourceException(SourceErrors.http(r.code)) }
        return r.body!!.byteStream()
    }

    /** The source a file address belongs to, by the start of the address. For the share reader in the player. */
    fun sourceFor(uri: String): Source? = _state.value.sources.filter { it.kind == "smb" && uri.startsWith(Smb.root(it), true) }.maxByOrNull { it.uri.length }

    fun readText(sourceId: String, uri: String): String = open(sourceId, uri).use { it.readBytes().toString(Charsets.UTF_8) }

    /** The course's JSON from the hub. Shared with [Hub]. */
    internal fun getJson(url: String, headers: Map<String, String> = emptyMap()): JsonObject {
        val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        http.newCall(req).execute().use { r ->
            if (r.code == 401 || r.code == 403) throw SourceException("Wrong pairing code.")
            if (!r.isSuccessful) throw SourceException(SourceErrors.http(r.code, "The hub"))
            return json.parseToJsonElement(r.body!!.string()).jsonObject
        }
    }
}

/** WebDAV, as NAS boxes, Nextcloud and many file servers speak it. Folders are read one level at a time. */
object WebDav {
    private val body = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/></d:prop></d:propfind>"""

    fun list(http: OkHttpClient, s: Source, onFile: () -> Unit = {}): List<Entry> {
        val root = s.uri.trimEnd('/') + "/"
        val rootPath = Uri.parse(root).encodedPath.orEmpty()
        val out = ArrayList<Entry>()
        fun walk(url: String, path: List<String>, depth: Int) {
            if (depth > 8) return
            val req = Request.Builder().url(url)
                .method("PROPFIND", body.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                .header("Depth", "1")
                .apply { if (s.user.isNotBlank()) header("Authorization", Credentials.basic(s.user, s.secret, Charsets.UTF_8)) }
                .build()
            val xml = http.newCall(req).execute().use { r ->
                if (r.code == 401) throw SourceException("The server did not take that user name and password.")
                if (r.code == 404) throw SourceException(if (depth == 0) "That folder is not on the server. Check the path after the address, letter for letter." else SourceErrors.WEBDAV_OFF)
                // A server with WebDAV off answers PROPFIND with "not allowed", or with its web page.
                if (r.code == 405 || r.code == 501 || r.code == 400) throw SourceException(SourceErrors.WEBDAV_OFF)
                if (!r.isSuccessful) throw SourceException(SourceErrors.http(r.code))
                val text = r.body!!.string()
                if (r.header("Content-Type").orEmpty().contains("html", true) || (text.contains("<html", true) && !text.contains("multistatus", true)))
                    throw SourceException(SourceErrors.WEBDAV_OFF)
                text
            }
            val here = Uri.parse(url).encodedPath.orEmpty().trimEnd('/')
            for (item in parse(xml)) {
                val p = item.href.let { if (it.startsWith("http")) Uri.parse(it).encodedPath.orEmpty() else it }.trimEnd('/')
                if (p == here || !p.startsWith(rootPath.trimEnd('/'))) continue
                val name = Uri.decode(p.substringAfterLast('/'))
                if (name.isBlank() || name.startsWith(".")) continue
                val full = Uri.parse(root).buildUpon().encodedPath(p + if (item.dir) "/" else "").build().toString()
                if (item.dir) walk(full, path + name, depth + 1) else { out += Entry(path + name, full, item.size); onFile() }
            }
        }
        walk(root, emptyList(), 0)
        return out
    }

    data class Item(val href: String, val dir: Boolean, val size: Long)

    /** Reads a PROPFIND answer. Namespace prefixes differ between servers, so only local names are matched. */
    fun parse(xml: String): List<Item> {
        val out = ArrayList<Item>()
        val resp = Regex("""<(?:\w+:)?response\b[^>]*>(.*?)</(?:\w+:)?response>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        for (m in resp.findAll(xml)) {
            val r = m.groupValues[1]
            val href = Regex("""<(?:\w+:)?href[^>]*>(.*?)</(?:\w+:)?href>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).find(r)?.groupValues?.get(1)?.trim() ?: continue
            val dir = Regex("""<(?:\w+:)?collection\b""", RegexOption.IGNORE_CASE).containsMatchIn(r)
            val size = Regex("""<(?:\w+:)?getcontentlength[^>]*>(\d+)<""", RegexOption.IGNORE_CASE).find(r)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            out += Item(href.replace("&amp;", "&"), dir, size)
        }
        return out
    }
}

/**
 * The Imperium desktop hub (API 3). It already sorts its courses, so its manifest is used as it is.
 * Lesson media is stored as "hub:<lessonId>" and turned into a stream address with the pairing code.
 */
object Hub {
    private fun base(s: Source) = s.uri.trim().trimEnd('/').let { if (it.startsWith("http")) it else "http://$it" }

    fun url(s: Source, uri: String): String {
        val b = base(s)
        val tok = "token=" + Uri.encode(s.secret)
        return when {
            uri.startsWith("hub:") -> "$b/api/stream?id=${Uri.encode(uri.removePrefix("hub:"))}&$tok"
            uri.startsWith("hubres:") -> "$b/api/resource?id=${Uri.encode(uri.removePrefix("hubres:"))}&$tok"
            uri.startsWith("hubpage:") -> "$b/api/page?id=${Uri.encode(uri.removePrefix("hubpage:"))}&$tok"
            uri.startsWith("hubcover:") -> "$b/api/cover?id=${Uri.encode(uri.removePrefix("hubcover:"))}&$tok"
            else -> uri
        }
    }

    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull
    private fun JsonObject.num(k: String) = this[k]?.jsonPrimitive?.longOrNull ?: 0L
    private fun JsonObject.bool(k: String) = this[k]?.jsonPrimitive?.booleanOrNull ?: false

    fun courses(store: CourseStore, s: Source): List<Course> {
        val b = base(s)
        val tok = "token=" + Uri.encode(s.secret)
        val lib = store.getJson("$b/api/library?$tok")
        return lib["courses"]?.jsonArray.orEmpty().map { it.jsonObject }.map { c ->
            val cid = c.str("id").orEmpty()
            val full = store.getJson("$b/api/course?id=${Uri.encode(cid)}&$tok")
            val modules = full["modules"]?.jsonArray.orEmpty().map { it.jsonObject }.map { m ->
                Module(
                    id = Layout.id(s.id, cid, m.str("id").orEmpty()),
                    title = m.str("title").orEmpty(),
                    lessons = m["lessons"]?.jsonArray.orEmpty().map { it.jsonObject }.map { l ->
                        val lid = l.str("id").orEmpty()
                        val hasVideo = l["video"] != null && l["video"].toString() != "null"
                        Lesson(
                            id = Layout.id(s.id, lid),
                            title = l.str("title").orEmpty(),
                            media = if (hasVideo) "hub:$lid" else "",
                            kind = if (hasVideo) "video" else "doc",
                            page = if (l["page"] != null && l["page"].toString() != "null") "hubpage:$lid" else "",
                            resources = l["resources"]?.jsonArray.orEmpty().map { it.jsonObject }.map { r ->
                                Resource(r.str("name").orEmpty(), "hubres:" + r.str("id").orEmpty(), r.str("ext").orEmpty(), r.num("size"))
                            },
                            size = l.num("sizeBytes"),
                            file = lid,
                        )
                    },
                )
            }
            Course(Layout.id(s.id, cid), s.id, c.str("title").orEmpty(), modules, if (c.bool("hasCover")) "hubcover:$cid" else "", System.currentTimeMillis())
        }
    }
}
