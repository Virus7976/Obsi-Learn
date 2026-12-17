package app.obsilearn

import app.obsilearn.data.searchLessons
import app.obsi.core.data.Transcripts

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import android.app.Application
import app.obsilearn.data.Library
import app.obsilearn.data.SourceErrors
import app.obsi.core.data.PlayQueue
import app.obsi.core.data.Playlists
import app.obsi.core.data.SettingsStore
import app.obsi.core.data.VaultStore
import app.obsi.core.update.SelfUpdate
import app.obsi.core.obsidian.ClipperImport
import app.obsilearn.player.PlayerHost
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ObsiLearnApp : Application(), app.obsi.core.ObsiHost {
    override lateinit var settings: SettingsStore
        private set
    lateinit var library: Library
        private set
    /** Your sources and the courses in them. */
    lateinit var courses: app.obsilearn.data.CourseStore
        private set
    lateinit var player: PlayerHost
        private set
    override lateinit var updates: SelfUpdate
        private set
    override lateinit var vaults: VaultStore
        private set
    lateinit var playlists: Playlists
        private set
    lateinit var queue: PlayQueue
        private set
    /** ObsiLearn's own settings: transcripts and course notes. */
    lateinit var learn: app.obsilearn.data.LearnSettingsStore
        private set
    /** Makes transcripts for lessons that have none. */
    lateinit var transcriber: app.obsilearn.data.Transcriber
        private set
    /** Lessons kept on the phone. */
    lateinit var offline: app.obsilearn.data.Offline
    /** The page and view of each lesson file, so it opens where you stopped. */
    lateinit var docPlaces: app.obsilearn.data.DocPlaces
    /** The words of transcripts and files, for search. */
    lateinit var textIndex: app.obsilearn.data.TextIndex
        private set
    lateinit var reviews: app.obsilearn.data.Reviews
    /** Each watch-through of a course. */
    lateinit var rounds: app.obsilearn.data.Rounds
        private set

    val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    private val noteUpdates = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    override val recentTags: kotlinx.coroutines.flow.StateFlow<List<String>> by lazy {
        settings.state.map { it.recentTags }.stateIn(appScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, settings.value.recentTags)
    }

    /** A video another Obsi app asked to open, and the second to start at. The app opens it and clears it. */
    val openItem = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, Double>?>(null)

    /** A highlight picked in search: the reader scrolls to it when it opens. Video id and second. */
    val pendingSeek = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, Double>?>(null)

    /** Set when the review reminder was tapped. The app opens Review and clears it. */
    val openReview = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** Set when the media notification was tapped. The app opens the playing video and clears it. */
    val openNowPlaying = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** A video whose new note needs your details before it saves. The app shows the save sheet for it. */
    val askSave = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** True while the app is on screen. */
    @Volatile var inForeground = false

    /** Fires with the video id when the queue starts the next video by itself. */
    val advanced = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1)

    override fun onCreate() {
        super.onCreate()
        app.obsi.core.Brand.init(app.obsi.core.ObsiApp.Learn)
        app.obsi.core.ObsiStart.onCreate(this)
        // Notes list the words saved from each video, under its highlights.
        app.obsilearn.obsidian.NoteBuilder.vocab = { app.obsi.core.data.Vocabulary.get(this).everything() }
        // The PDF library finds its own resource files through the app. It loads nothing until used.
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(applicationContext)
        app.obsi.core.share.SharedHighlights.source = ::sharedHighlights
        app.obsi.core.share.SharedSetup.source = { app.obsi.core.share.SharedSetup.of(settings.value) }
        app.obsi.core.share.SharedStyle.source = { app.obsi.core.share.ObsiStyle.of(settings.value) }
        app.obsi.core.share.SharedReview.due = { reviews.due(library.videos.value).map { shared(it.video, it.highlight) } }
        app.obsi.core.share.SharedReview.act = { key, action -> reviews.act(key, action) }
        app.obsi.core.share.SharedSearch.source = { q ->
            val videos = library.videos.value
            val titled = videos.associateBy { it.meta.id }
            val inside = runCatching { textIndex.searchLessons(q, videos, perItem = 2, limit = 20) }.getOrDefault(emptyList()).mapNotNull { f ->
                val v = titled[f.id] ?: return@mapNotNull null
                app.obsi.core.share.SharedHit(app.obsi.core.ObsiApp.Learn, "text", v.meta.title, placeOf(f.id, f.at), f.snippet, f.id, f.at.toString(), 30.0)
            }
            app.obsilearn.data.LibrarySearch.search(q, videos, playlists.all.value, place = { v, s -> placeOf(v.meta.id, s) }).mapNotNull { h ->
                when (h.kind) { app.obsilearn.data.HitKind.Video -> hitFor(h, "item"); app.obsilearn.data.HitKind.Highlight -> hitFor(h, "highlight"); else -> null }
            } + inside
        }
        settings = SettingsStore(this)
        vaults = VaultStore(this) { settings.value.vaultFolders }
        updates = SelfUpdate(this, settings)
        library = Library(this)
        reviews = app.obsilearn.data.Reviews(this)
        rounds = app.obsilearn.data.Rounds(this)
        playlists = Playlists(this)
        // The book web: context and links for every highlight, made by AI once you are done. Settings > AI.
        app.obsi.core.ai.HighlightContext.host = object : app.obsi.core.ai.HighlightContext.Host {
            override fun items() = library.videos.value.filter { it.highlights.isNotEmpty() }.map { v ->
                app.obsi.core.ai.HighlightContext.Item(v.meta.id, v.meta.title, v.meta.author, "lesson", v.highlights, done = v.done, opened = v.playedAt)
            }
            override fun doc(itemId: String): app.obsi.core.data.TranscriptDoc? {
                val v = library.get(itemId) ?: return null
                // A PDF, document or reading lesson has no transcript: read its text the way the reader does.
                if (v.meta.isFile) return fileDoc(v.meta)
                val tr = library.loadTranscript(itemId) ?: return null
                return app.obsi.core.data.TranscriptDoc.build(tr.cues, v.chapters, settings.value.lineLength, false)
            }
            override fun saveWeb(itemId: String, made: Map<String, app.obsi.core.ai.HighlightContext.Made>) {
                val mode = app.obsi.core.ai.HighlightContext.colourMode(this@ObsiLearnApp)
                library.edit(itemId) { x -> x.copy(highlights = x.highlights.map { h ->
                    val m = made[h.id] ?: return@map h
                    app.obsi.core.ai.HighlightContext.apply(h, m, mode)
                }) }
                // Already in the vault: the note gets the web a few seconds later.
                if (!settings.value.keepNotesUpdated || (library.get(itemId)?.clippedAt ?: 0L) <= 0L) return
                noteUpdates[itemId]?.cancel()
                noteUpdates[itemId] = appScope.launch {
                    kotlinx.coroutines.delay(6_000)
                    runCatching { app.obsilearn.obsidian.AutoClip.run(this@ObsiLearnApp, itemId, onlyExisting = true) }
                        .onFailure { android.util.Log.w("ObsiLearn", "note update failed", it) }
                }
            }
            override fun recolour(itemId: String, colours: Map<String, Int>) {
                library.edit(itemId) { x -> x.copy(highlights = x.highlights.map { h ->
                    val c = colours[h.id] ?: return@map h
                    h.copy(color = c, colourIdea = -1, colourWas = -1)
                }) }
                if (!settings.value.keepNotesUpdated || (library.get(itemId)?.clippedAt ?: 0L) <= 0L) return
                noteUpdates[itemId]?.cancel()
                noteUpdates[itemId] = appScope.launch {
                    kotlinx.coroutines.delay(6_000)
                    runCatching { app.obsilearn.obsidian.AutoClip.run(this@ObsiLearnApp, itemId, onlyExisting = true) }
                }
            }
            override fun knownTags() = library.videos.value.flatMap { x -> x.tags + x.highlights.flatMap { it.tags } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        }
        app.obsi.core.ai.HighlightContext.start(this, library.videos)
        // Highlights, places and review, the same on every device, through files in the vault.
        app.obsi.core.share.DeviceSync.add(app.obsi.core.share.DeviceSync.Collection("library", app.obsilearn.data.SavedVideo.serializer(), { it.meta.id }, { library.videos.value }, { library.replaceAll(it) }, library.videos))
        app.obsi.core.share.DeviceSync.add(app.obsi.core.share.DeviceSync.Collection("review", app.obsi.core.data.ReviewCard.serializer(), { it.id }, { reviews.cards.value.values.toList() }, { reviews.replaceAll(it) }, reviews.cards))
        app.obsi.core.share.DeviceSync.start(this)
        queue = PlayQueue(settings)
        learn = app.obsilearn.data.LearnSettingsStore(this)
        courses = app.obsilearn.data.CourseStore(this)
        offline = app.obsilearn.data.Offline(this, courses)
        offline.fetchFile = { sid, uri -> localFile(sid, uri) }
        // A saved lesson keeps its transcript too: the subtitle file or podcast link can be gone offline.
        offline.keepTranscript = keep@{ id ->
            if (library.loadTranscript(id) != null) return@keep
            val (course, _, lesson) = courses.find(id) ?: return@keep
            if (lesson.subs.isBlank()) return@keep
            val data = Transcripts.parseAny(courses.readText(course.sourceId, lesson.subs))
            if (data.cues.isNotEmpty()) library.saveTranscript(id, data)
        }
        offline.fillTranscripts()
        docPlaces = app.obsilearn.data.DocPlaces(this)
        textIndex = app.obsilearn.data.TextIndex(java.io.File(filesDir, "text-index"), { library.loadTranscript(it) }, { library.transcriptStamp(it) })
        // The decoder for transcripts reads shares through the app's share reader.
        app.obsi.core.speech.Pcm.customSource = { u -> if (u.scheme == "smb") app.obsilearn.data.Smb.media(courses.sourceFor(u.toString()), u.toString()) else null }
        transcriber = app.obsilearn.data.Transcriber(this, courses, offline, library) { learn.value }
        player = PlayerHost(this, app.obsilearn.data.LessonStreams(courses) { offline }) { settings.value }
        player.artworkFor = { id -> library.get(id)?.meta?.image?.let { img -> if (img.startsWith("hub")) courses.find(id)?.let { courses.playable(it.first.sourceId, img).first } else img } }
        // Every lesson has a place in the library, so search, highlights and review work for all of them.
        appScope.launch { courses.state.collect { library.sync(lessonMetas()) } }
        // Only a show or course you removed takes its lessons out. A refresh never does.
        courses.onRemoved = { ids -> appScope.launch { dropRemoved(ids) } }
        // A podcast you unfollow, or a course you remove: its note in the vault goes to Obsidian's trash (.trash),
        // where it can be put back.
        courses.onCoursesRemoved = { gone ->
            appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val s = settings.value
                val folder = notesFolder()
                gone.forEach { c -> app.obsi.core.obsidian.ObsiFolder.trash(this@ObsiLearnApp, s, folder, app.obsilearn.data.ProgressNotes.fileName(c) + ".md") }
            }
        }
        moveOldTranscriptKey()

        // A lesson saved while it plays goes on from the saved copy.
        appScope.launch {
            offline.saved.collect { saved ->
                val id = player.state.value.videoId ?: return@collect
                if (id in saved && offline.localStreams(id) != null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { player.moveToSaved(id) }
            }
        }

        // Time spent, for the shared stats: counted while something plays, in the app or in the background.
        appScope.launch {
            val log = app.obsi.core.data.Activity.log(this@ObsiLearnApp)
            while (true) { kotlinx.coroutines.delay(15_000); player.state.value.let { p -> if (p.playing) log.addTime(15, p.title) } }
        }
        // Long saves and transcripts keep running with the app in the background.
        appScope.launch {
            kotlinx.coroutines.flow.combine(offline.progress, transcriber.progress) { a, b -> a.size + b.size }.distinctUntilChanged().collect { n ->
                WorkService.update(this@ObsiLearnApp, n)
            }
        }
        watchProgressNotes()
        player.onEnded = {
            val ended = player.state.value.videoId
            ended?.let { finished(it); autoClip(it) }
            // Your own queue first; then the course goes on by itself.
            if (queue.ids.value.isNotEmpty()) playNextInQueue() else ended?.let { playNextInCourse(it) }
        }
        player.onWatched = { finished(it); autoClip(it) }
        // What plays next waits in the player's own list, so it starts by itself, even with the app closed.
        player.upNext = { cur -> upcoming(cur) }
        player.onAdvanced = { ended, started ->
            finished(ended); autoClip(ended)
            queue.remove(ended); queue.remove(started)
            advanced.tryEmit(started)
        }
        appScope.launch(kotlinx.coroutines.Dispatchers.Main) { queue.ids.collect { player.queueChanged() } }
        // No screen of the app on show: only the sound plays, so the phone does not fetch and draw a hidden picture.
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) = player.setSeen(true)
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) = player.setSeen(false)
        })
        // Save by itself at the first highlight, and keep clipped notes up to date. See NoteKeeper.
        app.obsi.core.data.NoteKeeper.watch(
            appScope,
            library.videos.map { l -> l.map { app.obsi.core.data.NoteKeeper.Item(it.meta.id, it.highlights, it.clippedAt) } },
            { settings.value },
            update = { id -> runCatching { app.obsilearn.obsidian.AutoClip.run(this@ObsiLearnApp, id, onlyExisting = true) } },
            first = { id -> autoClip(id) },
        )
        player.onPosition = { id, sec -> library.edit(id) { it.copy(positionSec = sec, playedAt = System.currentTimeMillis()) } }
        // The reminder alarm follows the settings.
        appScope.launch {
            settings.state.map { it.reviewReminder to it.reviewHour }.distinctUntilChanged().collect { (on, hour) ->
                ReviewReminder.schedule(this@ObsiLearnApp, on, hour)
            }
        }
        seedFromBundledClipperSettings()
        updates.checkIfDue()
    }

    /** Saves the highlights to Obsidian when a video ends, if that is switched on. */
    fun autoClip(id: String) {
        if (!settings.value.autoClip) return
        // It runs near the end and again at the end. The second run has work only if something changed.
        val now = library.get(id)?.highlights ?: return
        if (autoClipped[id] == now) return
        autoClipped[id] = now
        appScope.launch {
            val message = runCatching { app.obsilearn.obsidian.AutoClip.run(this@ObsiLearnApp, id) }.getOrNull() ?: return@launch
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                // A new note with empty fields waits for you: the save sheet opens, or a notification asks.
                if (message == app.obsilearn.obsidian.AutoClip.ASK) {
                    askSave.value = id
                    if (!inForeground) SaveAsk.post(this@ObsiLearnApp, id)
                    return@withContext
                }
                android.widget.Toast.makeText(this@ObsiLearnApp, message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private val autoClipped = HashMap<String, List<app.obsi.core.data.Highlight>>()

    /** What each lesson is called and where it sits, for the library. */
    private fun lessonMetas(): List<app.obsilearn.data.VideoMeta> = courses.state.value.courses.flatMap { c ->
        c.modules.flatMap { m ->
            m.lessons.map { l ->
                app.obsilearn.data.VideoMeta(
                    id = l.id, title = l.title, author = c.title, description = m.title,
                    link = "obsilearn://lesson/" + l.id, image = c.cover, course = c.title, module = m.title,
                )
            }
        }
    }

    /**
     * A lesson whose show or course you removed leaves the library, so search and lists stop finding it.
     * A lesson with something you made (highlights, tags, a pin, a playlist) stays.
     */
    /** The key once typed under Transcripts moves to the AI setup all apps share, once. */
    private fun moveOldTranscriptKey() {
        val l = learn.value
        if (l.cloudKey.isBlank()) return
        val p = when {
            l.cloudUrl.contains("groq") -> app.obsi.core.ai.AiProvider.Groq
            l.cloudUrl.contains("openai.com") -> app.obsi.core.ai.AiProvider.OpenAi
            else -> app.obsi.core.ai.AiProvider.Custom
        }
        app.obsi.core.ai.Ai.store(this).update { c ->
            c.copy(
                keys = if (c.keys[p.id].isNullOrBlank()) c.keys + (p.id to l.cloudKey) else c.keys,
                urls = if (p == app.obsi.core.ai.AiProvider.Custom) c.urls + (p.id to l.cloudUrl) else c.urls,
                speechProvider = c.speechProvider.ifBlank { p.id },
            )
        }
        learn.update { it.copy(cloudKey = "") }
    }

    private suspend fun dropRemoved(removed: Set<String>) {
        val inPlaylist = playlists.all.value.flatMapTo(HashSet()) { it.videoIds }
        val gone = library.videos.value.filter { v ->
            v.meta.id in removed && courses.find(v.meta.id) == null &&
                v.highlights.isEmpty() && v.tags.isEmpty() && !v.pinned && v.playlistId.isEmpty() && v.meta.id !in inPlaylist
        }
        if (gone.isEmpty()) return
        // The player must be stopped on the main thread.
        val ids = gone.mapTo(HashSet()) { it.meta.id }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            if (player.state.value.videoId in ids) player.stop()
            queue.ids.value.filter { it in ids }.forEach { queue.remove(it) }
            ids.forEach { offline.remove(it) }
            library.removeAll(ids)
        }
    }

    private val written = HashMap<String, String>()

    /** The vault folder for course notes: Obsi/ObsiLearn, unless you picked another. */
    fun notesFolder(): String = learn.value.notesFolder.trim('/').ifBlank { app.obsi.core.obsidian.ObsiFolder.of(settings.value) }

    /**
     * Before 0.6.3 course notes went to an ObsiLearn folder at the top of the vault. They move into the Obsi
     * folder once, so all Obsi apps share one folder. A note already there is never written over.
     */
    private fun moveOldNotesOnce() {
        val l = learn.value
        if (l.foldersMoved) return
        val old = l.notesFolder.trim('/')
        if (old == "ObsiLearn") learn.update { it.copy(notesFolder = "") }
        val s = settings.value
        if (!app.obsi.core.obsidian.VaultNotes.hasVault(s)) return
        if (old == "ObsiLearn" || old.isBlank()) {
            val to = app.obsi.core.obsidian.ObsiFolder.of(s)
            app.obsi.core.obsidian.ObsiFolder.moveAll(this, s, "ObsiLearn", to)
            if (l.hideFromSearch) {
                app.obsi.core.obsidian.VaultNotes.setExcluded(this, s, "ObsiLearn", false)
                app.obsi.core.obsidian.VaultNotes.setExcluded(this, s, to, true)
            }
        }
        learn.update { it.copy(foldersMoved = true) }
    }

    /**
     * Writes a course's note in the vault when its progress changes and nothing is playing,
     * so a sync tool gets a few calm writes and not one every few seconds.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun watchProgressNotes() {
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { moveOldNotesOnce() }
            kotlinx.coroutines.flow.combine(library.videos, player.state.map { it.playing }.distinctUntilChanged(), learn.state, rounds.state) { v: List<app.obsilearn.data.SavedVideo>, playing: Boolean, l: app.obsilearn.data.LearnSettings, _: Any -> Triple(v, playing, l) }
                .debounce(2500L)
                .collect { (videos, playing, l) ->
                    if (!l.progressNotes) return@collect
                    val byId = videos.associateBy { it.meta.id }
                    for (c in courses.courses) {
                        val sig = c.lessons.joinToString(",") { les ->
                            val v = byId[les.id]
                            (if (v?.done == true) "x" else "") + ((v?.positionSec ?: 0.0) / 10).toInt() + "/" + (v?.highlights?.size ?: 0)
                        } + c.title + "/r" + rounds.of(c.id).let { it.current.toString() + ":" + it.watches.values.sumOf { w -> w.size } }
                        if (written[c.id] == sig) continue
                        // While it plays, only a lesson that just got done is worth a write.
                        val before = written[c.id]
                        if (playing && before != null && before.count { it == 'x' } == sig.count { it == 'x' }) continue
                        if (app.obsilearn.data.ProgressNotes.write(this@ObsiLearnApp, settings.value, notesFolder(), c, byId, rounds.of(c.id))) written[c.id] = sig
                    }
                }
        }
    }

    /** Reads every course note in the vault and takes what another phone did there. Runs when the app comes back. */
    fun pullProgressNotes() {
        if (!learn.value.progressNotes) return
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val byId = library.videos.value.associateBy { it.meta.id }
            for (c in courses.courses) {
                val text = app.obsilearn.data.ProgressNotes.read(this@ObsiLearnApp, settings.value, notesFolder(), c) ?: continue
                // Rounds: an older note's ticks belong to a round that is over. A newer one means another phone started again.
                val noteRound = app.obsilearn.data.ProgressNotes.round(text)
                val here = rounds.of(c.id).current
                if (noteRound < here) continue
                if (noteRound > here) {
                    rounds.catchUp(c.id, noteRound, c.lessons.count { byId[it.id]?.done == true }, c.lessons.size)
                    c.lessons.forEach { les -> library.edit(les.id) { it.copy(doneAt = 0L, positionSec = 0.0) } }
                    continue
                }
                val changes = app.obsilearn.data.ProgressNotes.merge(app.obsilearn.data.ProgressNotes.parse(text), byId)
                for ((id, m) in changes) {
                    // The lesson playing now keeps its own place.
                    if (player.state.value.videoId == id && player.state.value.playing) continue
                    library.edit(id) { v ->
                        v.copy(
                            doneAt = if (m.done && !v.done) System.currentTimeMillis() else v.doneAt,
                            positionSec = m.pos, playedAt = m.at,
                        )
                    }
                }
            }
        }
    }

    /**
     * A copy of a lesson file on the phone, to open in another app. A file that is on the phone already is used
     * as it is. Returns a content address another app may read.
     */
    fun localCopy(sourceId: String, uri: String): android.net.Uri {
        if (uri.startsWith("content:")) return android.net.Uri.parse(uri)
        return androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", localFile(sourceId, uri))
    }

    /** The file on this phone, fetched from its source once and kept in the cache. A saved name keeps its type. */
    fun localFile(sourceId: String, uri: String): java.io.File {
        val dir = java.io.File(cacheDir, "open").also { it.mkdirs() }
        val raw = if (uri.startsWith("content:")) (runCatching {
            contentResolver.query(android.net.Uri.parse(uri), arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: uri.substringAfterLast("%2F")) else uri.substringAfterLast('/').substringBefore('?')
        val name = android.net.Uri.decode(raw).replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "file" }
        val f = java.io.File(dir, app.obsilearn.data.Layout.id(uri).take(8) + "-" + name)
        // A file saved for offline is used first, so a lesson's files open with no network.
        java.io.File(offline.filesDir, f.name).takeIf { it.length() > 0 }?.let { return it }
        if (uri.startsWith("file:")) return java.io.File(android.net.Uri.parse(uri).path.orEmpty())
        if (!f.exists() || f.length() == 0L) {
            val input = if (uri.startsWith("content:")) contentResolver.openInputStream(android.net.Uri.parse(uri)) ?: error("The file is gone.")
            else courses.open(sourceId, uri)
            val tmp = java.io.File(dir, f.name + ".part")
            input.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            tmp.renameTo(f)
        }
        return f
    }

    /** Opens a file in the app that shows it best: a PDF reader, a browser for a page, Office for slides. */
    fun openExternally(context: android.content.Context, uri: android.net.Uri) {
        val mime = contentResolver.getType(uri) ?: android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(uri.toString().substringAfterLast('.').lowercase()) ?: "*/*"
        val i = android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, mime)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(android.content.Intent.createChooser(i, "Open with").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { android.widget.Toast.makeText(context, "No app on this phone opens that file.", android.widget.Toast.LENGTH_SHORT).show() }
    }

    /** The picture for a lesson, or a lesson's file: its course's cover, kept the same way as for the course card. */
    fun lessonArt(id: String): Any? = (courses.find(id) ?: library.get(id)?.meta?.parent?.let { courses.find(it) })?.first?.let { coverModel(it) }

    /** The id of a lesson's file, as an item of its own. Made from the lesson and the file, so it never changes. */
    fun fileId(lessonId: String, uri: String) = "f" + app.obsilearn.data.Layout.id(lessonId, uri)

    /**
     * Makes sure a lesson's file has its own item, so its highlights, place and words are kept.
     * Returns the item id. Nothing is made for a file with no lesson.
     */
    /**
     * A file's text, built the same way the reader builds it, so the highlights' word numbers match.
     * Null when the file cannot be reached or has no text (a scan).
     */
    fun fileDoc(meta: app.obsilearn.data.VideoMeta): app.obsi.core.data.TranscriptDoc? = runCatching {
        val sourceId = courses.find(meta.parent)?.first?.sourceId.orEmpty()
        val f = localFile(sourceId, meta.file)
        val ext = meta.ext.ifBlank { app.obsilearn.ui.DocNav.ext(meta.file) }
        val out = app.obsilearn.data.DocText.build(f, ext, java.io.File(cacheDir, "pdf-pictures"), learn.state.value.cleanPdf) { src ->
            runCatching { android.net.Uri.fromFile(localFile(sourceId, app.obsilearn.data.DocText.resolve(meta.file, src))).toString() }.getOrNull()
        }
        app.obsilearn.data.DocText.article(out!!.html, meta.title).doc.takeIf { it.words.isNotEmpty() }
    }.onFailure { android.util.Log.w("ObsiLearn", "file text failed", it) }.getOrNull()

    fun fileItem(lessonId: String, uri: String, title: String, ext: String): String? {
        val (c, m, l) = courses.find(lessonId) ?: return null
        val id = fileId(lessonId, uri)
        if (library.get(id) == null) library.sync(listOf(app.obsilearn.data.VideoMeta(
            id = id, title = title.ifBlank { l.title }, author = c.title, description = l.title,
            link = "obsilearn://file/$id", image = c.cover, course = c.title, module = m.title,
            parent = lessonId, file = uri, ext = ext,
        )))
        return id
    }

    /** Where a highlight is, for people: a time in a lesson, or how far in for a file. */
    fun placeOf(id: String, at: Double): String {
        val meta = library.get(id)?.meta
        if (meta?.isFile == true) {
            val pct = if (meta.words > 0) (at * 100 / meta.words).toInt().coerceIn(0, 100) else -1
            return when { pct < 0 -> meta.ext.uppercase(); pct < 1 -> "Start of the " + meta.ext.uppercase(); else -> "$pct% in" }
        }
        return Transcripts.formatTime(at)
    }

    private val _indexing = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Float>>(emptyMap())
    /** Courses whose files are being read for search, 0..1. */
    val indexing: kotlinx.coroutines.flow.StateFlow<Map<String, Float>> = _indexing

    /**
     * Reads every file of a course once, so search finds words inside them before you open them.
     * Files already read are skipped. A file that cannot be read is skipped too.
     */
    fun indexFiles(courseId: String, done: (String) -> Unit) {
        val c = courses.course(courseId) ?: return
        if (courseId in _indexing.value) return
        val files = c.lessons.flatMap { l -> (listOf(Triple(l.page, l.title, "html")).filter { it.first.isNotBlank() } + l.resources.map { Triple(it.uri, it.title, it.ext) }).map { l to it } }
        if (files.isEmpty()) { done("This course has no files to read."); return }
        _indexing.value = _indexing.value + (courseId to 0f)
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            var ok = 0
            files.forEachIndexed { i, (l, f) ->
                val (uri, title, ext) = f
                runCatching {
                    val id = fileItem(l.id, uri, title, ext) ?: return@runCatching
                    if (textIndex.has(id)) { ok++; return@runCatching }
                    val local = localFile(c.sourceId, uri)
                    val out = app.obsilearn.data.DocText.build(local, ext, cleanPdf = learn.state.value.cleanPdf) ?: return@runCatching
                    val built = app.obsilearn.data.DocText.article(out.html, title)
                    if (built.doc.words.isEmpty()) return@runCatching
                    textIndex.putFile(id, built.doc.words.map { w -> built.doc.text.substring(w.charStart, w.charEnd) })
                    library.edit(id) { it.copy(meta = it.meta.copy(words = built.doc.words.size)) }
                    ok++
                }
                _indexing.value = _indexing.value + (courseId to (i + 1f) / files.size)
            }
            _indexing.value = _indexing.value - courseId
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                done(if (ok == files.size) "All ${files.size} files can be searched now." else "$ok of ${files.size} files can be searched now. The rest have no text that can be read.")
            }
        }
    }

    /** What went wrong, in words a person can act on. */
    fun explain(e: Throwable?): String = e?.let { app.obsilearn.data.SourceErrors.say(it) } ?: "Something went wrong. Try again."

    /** The lesson after this one in its course, or null at the end. */
    fun nextLesson(id: String): app.obsilearn.data.Lesson? {
        val c = courses.find(id)?.first ?: return null
        val all = c.lessons
        val i = all.indexOfFirst { it.id == id }
        return if (i < 0) null else all.getOrNull(i + 1)
    }

    /** A reading lesson that is next after the lesson that just ended. The lesson screen offers to open it. */
    val nextReading = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Plays the next lesson in the course when the one playing ends, or points at the next reading lesson. */
    /** What plays after [current]: your queue first, then the next lesson in the course. Null for a reading or nothing. */
    fun upcoming(current: String): app.obsilearn.player.PlayerHost.Upcoming? {
        queue.ids.value.asSequence().filter { it != current }.mapNotNull { library.get(it) }.firstOrNull()?.let { v ->
            return app.obsilearn.player.PlayerHost.Upcoming(v.meta.id, v.meta.title, v.meta.author, v.resumeSec.takeIf { !v.done } ?: 0.0)
        }
        if (queue.ids.value.any { it != current }) return null
        if (!learn.value.autoNext) return null
        val n = nextLesson(current) ?: return null
        if (n.media.isBlank()) return null
        val v = library.get(n.id) ?: return null
        return app.obsilearn.player.PlayerHost.Upcoming(n.id, v.meta.title, v.meta.author, v.positionSec.takeIf { !v.done } ?: 0.0)
    }

    private fun playNextInCourse(endedId: String) {
        if (!learn.value.autoNext) return
        val n = nextLesson(endedId) ?: return
        if (n.media.isBlank()) { nextReading.value = n.id; return }
        val v = library.get(n.id) ?: return
        player.load(n.id, v.meta.title, v.meta.author, v.positionSec.takeIf { !v.done } ?: 0.0, force = true)
        advanced.tryEmit(n.id)
    }

    /** The picture for a course card. Pictures that need a login are fetched once and kept. */
    fun coverModel(c: app.obsilearn.data.Course): Any? {
        if (c.cover.isBlank()) return null
        if (c.cover.startsWith("content:") || c.cover.startsWith("http")) {
            val kind = courses.source(c.sourceId)?.kind
            if (kind != "webdav" || c.cover.startsWith("content:")) return c.cover
        }
        val f = java.io.File(filesDir, "covers/${c.id}.img")
        if (f.exists() && f.length() > 0) return f
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                f.parentFile?.mkdirs()
                courses.open(c.sourceId, c.cover).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                // Tell the cards to look again.
                courses.editCourse(c.id) { it.copy(scannedAt = it.scannedAt + 1) }
            }.onFailure { f.delete() }
        }
        return null
    }

    /** Adds a video link or file as a lesson in "Links", and returns the lesson id. */
    suspend fun addLink(link: String): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val sid = "links"
        val s = courses.source(sid)
        val lines = (s?.uri.orEmpty().lines().filter { it.isNotBlank() } + link.trim()).distinct()
        courses.addSource(app.obsilearn.data.Source(sid, "links", "Links", lines.joinToString("\n"), addedAt = s?.addedAt ?: System.currentTimeMillis()))
        // Off the screen's thread: a scan that waits must never freeze the app.
        runCatching { courses.scan(sid) }
        app.obsilearn.data.Layout.id(sid, link.trim())
    }

    /** Reads a source again and tells you how it went. */
    fun rescan(sourceId: String, done: (String) -> Unit = {}) {
        appScope.launch {
            val msg = runCatching { courses.scan(sourceId) }.fold(
                { n -> if (n == 0) "No lessons found there." else if (n == 1) "Found 1 course." else "Found $n courses." },
                { e -> SourceErrors.say(e) },
            )
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { done(msg) }
        }
    }

    /** Takes a video off this phone: playback, queue, saved audio, playlists and library. */
    fun removeVideo(id: String) {
        if (player.state.value.videoId == id) player.stop()
        queue.remove(id)
        offline.remove(id)
        playlists.all.value.filter { id in it.videoIds }.forEach { playlists.removeVideo(it.id, id) }
        library.remove(id)
    }

    /** Done by hand. It works like watching to the end, and a finished video has no place in the queue. */
    fun setDone(id: String, done: Boolean) {
        if (done) { markWatched(id); queue.remove(id) }
        else library.edit(id) { it.copy(doneAt = 0L) }
    }

    /** A lesson was watched or read to the end: done, and one more watch in its course's history. */
    fun finished(id: String) {
        markWatched(id)
        courses.find(id)?.first?.let { rounds.recordWatch(it.id, id) }
    }

    /** Starts the course again: every lesson not done and back at the start. The round before is kept. */
    fun startNewRound(courseId: String) {
        val c = courses.courses.firstOrNull { it.id == courseId } ?: return
        val done = c.lessons.count { library.get(it.id)?.done == true }
        rounds.startNew(courseId, done, c.lessons.size)
        val now = System.currentTimeMillis()
        c.lessons.forEach { l -> library.edit(l.id) { it.copy(doneAt = 0L, positionSec = 0.0, playedAt = now) } }
    }

    /** A video was watched to the end. It counts as done, and leaves every playlist that is set to drop watched videos. */
    fun markWatched(id: String) {
        if (library.get(id)?.done == false) app.obsi.core.data.Activity.log(this).finished()
        library.edit(id) { if (it.done) it else it.copy(doneAt = System.currentTimeMillis()) }
        playlists.all.value.filter { it.removeWhenWatched && id in it.videoIds }.forEach { p ->
            playlists.removeVideo(p.id, id)
            // An imported playlist hides its videos from the library. Let this one go there.
            if (library.get(id)?.playlistId == p.id) library.edit(id) { it.copy(playlistId = "") }
        }
    }

    /** Every lesson is in the library already. True when the lesson is known. */
    suspend fun addToLibrary(id: String): Boolean = library.get(id) != null

    /** Starts the next queued video. Skips ids that are no longer in the library. */
    fun playNextInQueue() {
        while (true) {
            val id = queue.pop() ?: return
            val v = library.get(id) ?: continue
            // Starts where you stopped, like opening it yourself.
            player.load(id, v.meta.title, v.meta.author, v.resumeSec.takeIf { !v.done } ?: 0.0, force = true)
            advanced.tryEmit(id)
            return
        }
    }

    /** First launch: load the clipper templates that ship inside the app. */
    override fun sampleVariables(s: app.obsi.core.data.AppSettings): Map<String, String> {
        val v = library.videos.value.maxByOrNull { maxOf(it.playedAt, it.updatedAt) } ?: return emptyMap()
        val lines = library.loadTranscript(v.meta.id)?.let { Transcripts.toLines(it.cues, s.lineLength, v.chapters) }.orEmpty()
        return app.obsilearn.obsidian.NoteBuilder.variables(v, lines, s)
    }

    override fun previewLockScreen(context: android.content.Context) = LockScreenActivity.launch(context)

    @androidx.compose.runtime.Composable
    override fun IconPicker() = app.obsilearn.ui.AppIconPicker()

    /** Every highlight, for the other Obsi apps to show. */

    /** This app's answer when another Obsi app searches. */
    private fun hitFor(h: app.obsilearn.data.Hit, kind: String) = app.obsi.core.share.SharedHit(
        app = app.obsi.core.ObsiApp.Learn, kind = kind, title = h.title, subtitle = h.subtitle, snippet = h.snippet.orEmpty(),
        itemId = h.videoId, at = if (kind == "item") "" else h.sec.toString(), score = h.score,
        color = if (kind == "highlight") app.obsi.core.data.HighlightColors.getOrNull(h.color)?.ui ?: 0 else 0,
    )

    private fun sharedHighlights(): List<app.obsi.core.share.SharedHighlight> =
        library.videos.value.flatMap { v -> v.highlights.map { h -> shared(v, h) } }

    private fun shared(v: app.obsilearn.data.SavedVideo, h: app.obsi.core.data.Highlight) = app.obsi.core.share.SharedHighlight(
        app = app.obsi.core.ObsiApp.Learn, itemId = v.meta.id, itemTitle = v.meta.title, text = h.text, note = h.note,
        color = HighlightColors.getOrNull(h.color)?.ui ?: 0xFFF2C14E, at = h.startSec.toString(),
        place = v.meta.course.ifBlank { v.meta.author } + " · " + placeOf(v.meta.id, h.startSec), created = h.createdAt.takeIf { it > 0 } ?: v.addedAt, tags = h.tags, key = h.id, about = h.about, headline = h.headline,
    )

    private fun seedFromBundledClipperSettings() {
        if (settings.value.templates.isNotEmpty()) return
        runCatching {
            val text = assets.open("default_clipper_settings.json").bufferedReader().use { it.readText() }
            settings.update { ClipperImport.apply(text, it) }
        }
    }
}
