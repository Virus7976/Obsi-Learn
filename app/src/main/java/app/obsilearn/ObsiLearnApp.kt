package app.obsilearn

import app.obsilearn.ui.withoutPrivateLessons
import app.obsi.core.widget.ContinueText
import app.obsi.core.widget.WidgetSource
import app.obsi.core.widget.widgetDeck

import app.obsilearn.data.searchLessons
import app.obsi.core.data.Transcripts
import app.obsi.core.folder.Filed
import app.obsi.core.folder.Folder
import app.obsi.core.folder.FolderSpace
import app.obsi.core.folder.FolderTree
import app.obsi.core.folder.FolderView

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import android.app.Application
import app.obsilearn.data.Library
import app.obsilearn.data.Layout
import app.obsilearn.data.SharedCourse
import app.obsilearn.data.Source
import app.obsilearn.data.SourceErrors
import app.obsilearn.data.fraction
import app.obsilearn.data.PodcastSmarts
import app.obsi.core.data.PlayQueue
import app.obsi.core.data.Playlists
import app.obsi.core.data.SettingsStore
import app.obsi.core.data.VaultStore
import app.obsi.core.update.SelfUpdate
import app.obsi.core.obsidian.ClipperImport
import app.obsi.core.player.PlayerHost
import app.obsi.core.player.PlayerApp
import app.obsi.core.player.QuickHighlight
import app.obsi.core.player.LockScreenActivity
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

class ObsiLearnApp : Application(), app.obsi.core.ObsiHost, PlayerApp, app.obsi.core.widget.WidgetPlayerApp, WidgetSource, app.obsi.core.notify.NoticeHost {
    override lateinit var settings: SettingsStore
        private set
    lateinit var library: Library
        private set
    /** Your sources and the courses in them. */
    lateinit var courses: app.obsilearn.data.CourseStore
        private set

    /**
     * The folders of courses, and of podcasts: the shared folder system of every Obsi app. Each course keeps
     * its one folder in [app.obsilearn.data.Course.folder]; empty folders and your order are kept by core.
     */
    val courseFolders: FolderSpace by lazy { learnFolders(podcasts = false) }
    val podcastFolders: FolderSpace by lazy { learnFolders(podcasts = true) }

    /** A podcast you follow, not a course. */
    internal fun isFeed(c: app.obsilearn.data.Course) = courses.source(c.sourceId)?.kind == "feed"

    private fun learnFolders(podcasts: Boolean) = FolderSpace(
        space = if (podcasts) "podcasts" else "courses",
        noun = if (podcasts) "podcast" else "course",
        nouns = if (podcasts) "podcasts" else "courses",
        top = if (podcasts) "Podcasts" else "Courses",
        read = { courses.state.value.courses.filter { isFeed(it) == podcasts }.map { Filed(it.id, it.folder) } },
        write = { moves -> courses.editCourses(moves.keys) { c -> moves[c.id]?.let { c.copy(folder = it) } ?: c } },
    )

    /**
     * The folders as the screens show them. [all] is every course of the kind, so a count can include private
     * ones while unlocked; [shown] are the ones on the page now (not hidden, not private).
     */
    fun folderView(podcasts: Boolean, all: List<app.obsilearn.data.Course>, shown: Collection<String>, records: List<Folder>, hidden: Set<String>, unlocked: Boolean): FolderView {
        val space = if (podcasts) "podcasts" else "courses"
        val list = all.filter { isFeed(it) == podcasts }
        return FolderView(
            space, list.map { Filed(it.id, it.folder) }, shown.toHashSet(), records.filter { it.space == space },
            app.obsi.core.lock.PrivateRules.ids(hidden, FolderTree.KIND), unlocked,
        )
    }

    /**
     * True when the course sits in a private folder, so it shows only in Settings › Private. [hidden] is the set
     * of private keys to go by: screens pass [app.obsi.core.lock.PrivateMarks.inLists], so while Private is open
     * the folder's courses show like any other. The default (every mark) is for widgets, sync and the vault.
     */
    fun inPrivateFolder(c: app.obsilearn.data.Course, hidden: Set<String> = app.obsi.core.lock.PrivateMarks.hidden.value): Boolean {
        val marks = app.obsi.core.lock.PrivateRules.ids(hidden, FolderTree.KIND)
        if (marks.isEmpty() || c.folder.isBlank()) return false
        return FolderTree.hiddenBy(c.folder, FolderTree.privatePaths(if (isFeed(c)) "podcasts" else "courses", marks))
    }
    override lateinit var player: PlayerHost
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

    override val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    private val noteUpdates = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    override val recentTags: kotlinx.coroutines.flow.StateFlow<List<String>> by lazy {
        settings.state.map { it.recentTags }.stateIn(appScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, settings.value.recentTags)
    }

    /** A video another Obsi app asked to open, and the second to start at. The app opens it and clears it. */
    val openItem = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, Double>?>(null)

    /** A highlight picked in search: the reader scrolls to it when it opens. Video id and second. */
    val pendingSeek = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, Double>?>(null)

    /** A course to open, like one just made from files shared in. The app opens it and clears it. */
    val openCourseAsk = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Set when the review reminder was tapped. The app opens Review and clears it. */
    val openReview = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** Set when the media notification was tapped. The app opens the playing video and clears it. */
    val openNowPlaying = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** Set when the new-episodes notification was tapped. Home opens Podcasts and clears it. */
    val openPodcasts = kotlinx.coroutines.flow.MutableStateFlow(false)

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
        // NFC tags: ObsiLearn's own actions (its screens, a course, the next lesson, the queue, a podcast).
        LearnNfc.register(this)
        // Notes list the words saved from each video, under its highlights.
        app.obsilearn.obsidian.NoteBuilder.vocab = { app.obsi.core.data.Vocabulary.get(this).everything() }
        // Notes name the voices in a transcript the way you named them in the reader.
        app.obsilearn.obsidian.NoteBuilder.speakerNames = { id -> SpeakerNames.get(this).of(id) }
        // The PDF library finds its own resource files through the app. It loads nothing until used.
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(applicationContext)
        app.obsi.core.share.SharedHighlights.source = ::sharedHighlights
        app.obsi.core.share.SharedSetup.source = { app.obsi.core.share.SharedSetup.of(settings.value) }
        app.obsi.core.share.SharedStyle.source = { app.obsi.core.share.ObsiStyle.of(settings.value) }
        app.obsi.core.share.SharedSettings.source = { settings.value }
        app.obsi.core.share.SharedReview.due = { reviews.today(shownLessons(), settings.state.value).map { shared(it.item, it.highlight) } }
        app.obsi.core.share.SharedReview.act = { key, action -> reviews.act(key, action) }
        app.obsi.core.share.SharedSearch.source = { q ->
            val videos = shownLessons()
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
            // Lessons of private courses never go to the AI service.
            override fun items() = shownLessons().filter { it.highlights.isNotEmpty() }.map { v ->
                app.obsi.core.ai.HighlightContext.Item(v.meta.id, v.meta.title, v.meta.author, "lesson", v.highlights, done = v.done, opened = v.playedAt)
            }
            override fun doc(itemId: String): app.obsi.core.data.TranscriptDoc? {
                val v = library.get(itemId)?.takeIf { listOf(it).withoutPrivateLessons(this@ObsiLearnApp).isNotEmpty() } ?: return null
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
                    app.obsi.core.data.NoteKeeper.report(itemId, runCatching { app.obsilearn.obsidian.AutoClip.run(this@ObsiLearnApp, itemId, onlyExisting = true) }
                        .getOrElse { app.obsi.core.obsidian.AutoSave.NOT_SAVED + (it.message ?: "something went wrong.") })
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
                    app.obsi.core.data.NoteKeeper.report(itemId, runCatching { app.obsilearn.obsidian.AutoClip.run(this@ObsiLearnApp, itemId, onlyExisting = true) }
                        .getOrElse { app.obsi.core.obsidian.AutoSave.NOT_SAVED + (it.message ?: "something went wrong.") })
                }
            }
            override fun knownTags() = shownLessons().flatMap { x -> x.tags + x.highlights.flatMap { it.tags } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        }
        app.obsi.core.ai.HighlightContext.start(this, library.videos)
        // Tags for lessons with none: when a course is added, and the ones added before, slowly. Settings > AI.
        app.obsi.core.ai.AutoTags.host = object : app.obsi.core.ai.AutoTags.Host {
            override val nouns = "lessons"
            override fun items(): List<app.obsi.core.ai.AutoTags.Item> {
                // Only lessons of a course that is read and not private (nor in a private folder) may go to the
                // AI service: a lesson whose course is not known yet counts as private.
                val all = courses.state.value.courses
                val gone = app.obsilearn.ui.privateLessonIds(this@ObsiLearnApp)
                val open = all.filterNot { inPrivateFolder(it) }.flatMapTo(HashSet()) { c -> c.lessons.map { it.id } }
                return library.videos.value.filter { !it.meta.isFile }.map { v ->
                    app.obsi.core.ai.AutoTags.Item(
                        v.meta.id, v.meta.title, v.tags, added = v.addedAt,
                        private = v.meta.id in gone || v.meta.id !in open,
                    )
                }
            }
            override fun about(id: String): String {
                val v = library.get(id) ?: return ""
                return listOf(
                    v.meta.course.takeIf { it.isNotBlank() }?.let { "Course: $it" }.orEmpty(),
                    v.meta.module.takeIf { it.isNotBlank() }?.let { "Module: $it" }.orEmpty(),
                    v.meta.description,
                ).filter { it.isNotBlank() }.joinToString("\n")
            }
            override fun knownTags() = shownLessons().flatMap { x -> x.tags + x.highlights.flatMap { it.tags } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
            override fun addTags(id: String, tags: List<String>) { library.edit(id) { x -> x.copy(tags = (x.tags + tags).distinctBy { it.lowercase() }) } }
            override fun removeTags(id: String, tags: List<String>) { library.edit(id) { x -> x.copy(tags = x.tags.filterNot { t -> tags.any { it.equals(t, true) } }) } }
        }
        app.obsi.core.ai.AutoTags.start(this, library.videos)
        // Find the source: who first said a quote in a lesson, from Wikiquote. See SourceFinder.
        app.obsi.core.source.SourceFinder.host = object : app.obsi.core.source.SourceFinder.Host {
            // Lessons of private courses are never looked up on the web.
            override fun items() = shownLessons().filter { it.highlights.isNotEmpty() }.map { v ->
                app.obsi.core.source.SourceFinder.Item(v.meta.id, v.meta.title, v.meta.author, "lesson", v.highlights, description = v.meta.description, notePath = v.notePath)
            }
            override fun save(itemId: String, highlightId: String, source: app.obsi.core.data.QuoteSource?) {
                library.edit(itemId) { x -> x.copy(highlights = x.highlights.map { if (it.id == highlightId) it.copy(source = source) else it }) }
            }
        }
        app.obsi.core.source.SourceFinder.start(this, library.videos)
        // Highlights, places and review, the same on every device, through files in the vault.
        // Sync waits for the library file to be read, so an empty list is never taken for "everything removed".
        // A lesson changed on two phones is joined, not replaced: highlights from both stay, the newer place wins.
        app.obsi.core.share.DeviceSync.add(app.obsi.core.share.DeviceSync.Collection(
            "library", app.obsilearn.data.SavedVideo.serializer(), { it.meta.id }, { library.loadedVideos() }, { library.replaceAll(it) }, library.videos,
            edit = { step -> library.syncEdit(step) },
            combine = { newer, older -> app.obsilearn.data.combineLessons(newer, older) },
            quiet = { app.obsilearn.data.quietForSync(it) },
        ))
        app.obsi.core.share.DeviceSync.add(app.obsi.core.share.DeviceSync.Collection("review", app.obsi.core.data.ReviewCard.serializer(), { it.id }, { reviews.cards.value.values.toList() }, { reviews.replaceAll(it) }, reviews.cards))
        app.obsi.core.share.DeviceSync.add(app.obsi.core.share.DeviceSync.Collection("playlists", app.obsi.core.data.Playlist.serializer(), { it.id }, { playlists.all.value }, { playlists.replaceAll(it) }, playlists.all))
        app.obsi.core.share.DeviceSync.start(this)
        // Picked highlights go to the vault for the Spaced Writing plugin.
        app.obsi.core.share.ReviewShare.start(this, reviews)
        // A note in the vault for each word saved here. Settings > AI > Word notes.
        app.obsi.core.ai.WordNotes.start(this)
        app.obsi.core.ui.Dictionary.start(this)
        queue = PlayQueue(settings)
        learn = app.obsilearn.data.LearnSettingsStore(this)
        courses = app.obsilearn.data.CourseStore(this)
        offline = app.obsilearn.data.Offline(this, courses)
        offline.fetchFile = { sid, uri -> localFile(sid, uri) }
        offline.wifiOnly = { learn.value.wifiOnly }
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
        player = PlayerHost(this, app.obsilearn.data.LessonStreams(this, courses) { offline }, { settings.value })
        // How long a lesson is, once the player knows: "N min left", progress bars and notes need it.
        player.onDuration = { id, sec ->
            val d = sec.toInt()
            if (d > 0 && library.get(id)?.meta?.let { !it.isFile && it.durationSec != d } == true) library.edit(id) { it.copy(meta = it.meta.copy(durationSec = d)) }
        }
        // A failure away from home, or with no network, says so, not a raw error.
        SourceErrors.network = {
            val cm = getSystemService(android.net.ConnectivityManager::class.java)
            val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            SourceErrors.Net(
                online = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
                local = caps != null && (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)),
            )
        }
        player.explain = { e -> SourceErrors.say(e, player.state.value.videoId?.let { courses.find(it) }?.first?.sourceId?.let { courses.source(it) }) }
        player.artworkFor = { id -> library.get(id)?.meta?.image?.let { img -> if (img.startsWith("hub")) courses.find(id)?.let { courses.playable(it.first.sourceId, img).first } else img } }
        // A lesson of a private course (or of one in a private folder) says "Private" on the notification and the
        // Now playing widget, and skips the lock screen player.
        player.isPrivate = { id -> id in app.obsilearn.ui.privateLessonIds(this) || courses.find(id)?.first?.let { inPrivateFolder(it) } == true }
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
                val names = app.obsilearn.data.ProgressNotes.names(courses.courses + gone)
                gone.forEach { c -> app.obsi.core.obsidian.ObsiFolder.trash(this@ObsiLearnApp, s, folder, (names[c.id] ?: app.obsilearn.data.ProgressNotes.fileName(c)) + ".md") }
            }
        }
        moveOldTranscriptKey()

        // The lesson that starts gets its transcript laid out at once, so Highlight on the notification answers quickly.
        appScope.launch {
            player.state.map { it.videoId }.distinctUntilChanged().collect { id -> if (id != null) runCatching { QuickHighlight.warm(lockHost, id) } }
        }

        // A lesson saved while it plays goes on from the saved copy.
        appScope.launch {
            offline.saved.collect { saved ->
                val id = player.state.value.videoId ?: return@collect
                if (id in saved && offline.localStreams(id) != null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { player.moveToSaved(id) }
            }
        }

        // Time spent, for the shared stats: counted from when it starts playing to when it stops, in the app or in
        // the background. Nothing wakes every 15 seconds any more; the time is written on pause and every few minutes.
        appScope.launch {
            val key = Any()
            player.state.map { p -> Triple(p.playing, p.videoId.orEmpty(), p.title) }.distinctUntilChanged().collect { (playing, id, shown) ->
                val title = if (id in app.obsilearn.ui.privateLessonIds(this@ObsiLearnApp)) "" else shown
                if (playing) app.obsi.core.data.TimeCount.begin(this@ObsiLearnApp, key, title) else app.obsi.core.data.TimeCount.end(key)
            }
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
            // The sleep timer was set to the end of this lesson: nothing more plays.
            if (!player.sleepAtEndHit()) {
                // Your own queue first; then the course goes on by itself.
                if (queue.ids.value.isNotEmpty()) playNextInQueue() else ended?.let { playNextInCourse(it) }
            }
            // Nothing went on by itself and you are away: "Lesson done" with What stuck? and Next lesson.
            ended?.let { lessonDoneNotice(it) }
        }
        player.onWatched = { finished(it); autoClip(it) }
        // What plays next waits in the player's own list, so it starts by itself, even with the app closed.
        player.upNext = { cur -> upcoming(cur) }
        // Next on the widget: the lesson you left is not marked done, and the queue moves on.
        player.onSkipped = { left, started ->
            queue.remove(left); queue.started(started)
            advanced.tryEmit(started)
        }
        player.onAdvanced = { ended, started ->
            finished(ended); autoClip(ended)
            queue.remove(ended); queue.started(started)
            advanced.tryEmit(started)
        }
        // Previous went back: a lesson you left from your own queue goes back to its front, so Next plays it again.
        // With no queue, Next is the course's next lesson, which is the one you left.
        player.onWentBack = { left, started ->
            if (queue.ids.value.isNotEmpty()) queue.putFirst(listOf(left))
            queue.nowPlaying(started)
            advanced.tryEmit(started)
        }
        appScope.launch(kotlinx.coroutines.Dispatchers.Main) { queue.ids.collect { player.queueChanged() } }
        // No screen of the app on show: only the sound plays, so the phone does not fetch and draw a hidden picture.
        // The lock screen player does not count as the app on show.
        app.obsi.core.player.SeenScreens.watch(this) { seen -> player.setSeen(seen); if (!seen) player.savePosition() }
        // Opening the app reads again, quietly, each source last read over six hours ago that the phone can reach now.
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) { refreshStale(); tidyWatched() }
        })
        watchHeldSaves()
        // Save by itself at the first highlight, and keep clipped notes up to date. See NoteKeeper.
        app.obsi.core.data.NoteKeeper.watch(
            appScope,
            // Lessons of private courses are left out: making a course private stops new writes to its notes.
            library.videos.map { l -> l.withoutPrivateLessons(this@ObsiLearnApp).map { app.obsi.core.data.NoteKeeper.Item(it.meta.id, it.highlights, it.clippedAt) } },
            { settings.value },
            update = { id -> app.obsilearn.obsidian.AutoClip.run(this@ObsiLearnApp, id, onlyExisting = true) },
            first = { id -> autoClip(id, quiet = true) },
            waitingFile = java.io.File(filesDir, "notes-waiting.json"),
        )
        // The place goes to its own small file, not into the whole library each time. See Library.setPlace.
        player.onPosition = { id, sec -> library.setPlace(id, sec) }
        // Each course keeps its own speed: set it once, and every lesson of that course plays at it.
        player.speedFor = { id -> courses.find(id)?.first?.id?.let { learn.value.speeds[it] } }
        // A short-lived speed (2x while the picture is held down) is never kept as the course's speed.
        player.onSpeed = { id, speed ->
            val cid = courses.find(id)?.first?.id
            if (cid != null && !player.speedIsTemporary && learn.value.speeds[cid] != speed) learn.update { it.copy(speeds = it.speeds + (cid to speed)) }
        }
        // The sleep timer fades out, and a shake gives it the same time again.
        app.obsi.core.player.SleepShake.watch(this, player, appScope)
        // Played again after a long pause: a few seconds back, so the sentence makes sense again.
        app.obsi.core.player.PickUp.watch(player, appScope) { learn.value.pickUpBack }
        // A lesson that starts playing gets the next two saved behind it, when that is on.
        appScope.launch {
            player.state.map { it.videoId to it.playing }.distinctUntilChanged().collect { (id, playing) ->
                if (id != null && playing) runCatching { saveAhead(id) }
            }
        }
        // The reminder alarm follows the settings.
        appScope.launch {
            settings.state.map { it.reviewReminder to it.reviewHour }.distinctUntilChanged().collect { (on, hour) ->
                ReviewReminder.schedule(this@ObsiLearnApp, on, hour)
            }
        }
        // New episodes once a day: the alarm follows the setting.
        appScope.launch {
            learn.state.map { it.episodeDigest to it.digestHour }.distinctUntilChanged().collect { (on, hour) ->
                EpisodeDigest.schedule(this@ObsiLearnApp, on, hour)
            }
        }
        // A show's intro and outro (the show's menu > Skip intro and outro) are skipped like sponsors in ObsiTube:
        // a jump with a notice and Undo. Looked up off the main thread when an episode starts.
        player.skipLookup = { id -> podcastSkips(id) }
        // An episode whose feed gives a chapters file gets its chapters the first time it plays.
        appScope.launch {
            player.state.map { it.videoId }.distinctUntilChanged().collect { id -> if (id != null) feedChapters(id) }
        }
        // Listening to a file keeps your place in it, like reading does. At most every 10 seconds.
        var lastListenPlace = 0L
        app.obsi.core.speech.ReadAloud.get(this).onPlace = { id, word ->
            val now = System.currentTimeMillis()
            if (now - lastListenPlace > 10_000 && library.get(id)?.meta?.isFile == true) {
                lastListenPlace = now
                appScope.launch { library.edit(id) { it.copy(positionSec = word.toDouble(), playedAt = now) } }
            }
        }
        seedFromBundledClipperSettings()
        // A .obsi file from Save and share opens its lesson here, with its highlights.
        app.obsilearn.ui.LearnExport.install(this)
        // No update check here: SelfUpdate looks when the app comes to the front, so a start by a widget or the
        // player in the background never goes to the network.
    }

    /**
     * Saves the highlights to Obsidian when a video ends, if that is switched on. Nothing is asked.
     * [quiet]: asked by NoteKeeper (it checks the setting itself), so a note that worked is not announced.
     */
    fun autoClip(id: String, quiet: Boolean = false) {
        if (!quiet && !settings.value.autoClip) return
        // It runs near the end and again at the end. The second run has work only if something changed.
        // A private course's lessons get nothing new in their notes.
        val now = library.get(id)?.takeIf { listOf(it).withoutPrivateLessons(this).isNotEmpty() }?.highlights ?: return
        if (!autoSaves.begin(id, now)) return
        appScope.launch {
            val result = runCatching { app.obsilearn.obsidian.AutoClip.run(this@ObsiLearnApp, id) }
            // Only a save that worked stops the next try. A failed one runs again at the next chance.
            val again = autoSaves.end(id, now, result.isSuccess && app.obsilearn.obsidian.AutoClip.worked(result.getOrNull()))
            val message = result.getOrElse { app.obsi.core.obsidian.AutoSave.NOT_SAVED + (it.message ?: "something went wrong.") }
            // A failure waits in Settings › Vaults and is tried again; it is not shown each time.
            app.obsi.core.data.NoteKeeper.report(id, message)
            app.obsi.core.data.NoteKeeper.toShow(message, quiet)?.let { text ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    android.widget.Toast.makeText(this@ObsiLearnApp, text, android.widget.Toast.LENGTH_LONG).show()
                }
            }
            if (again) autoClip(id, quiet)
        }
    }

    private val autoSaves = app.obsi.core.obsidian.AutoSave.Guard()

    /** What each lesson is called and where it sits, for the library. */
    private fun lessonMetas(): List<app.obsilearn.data.VideoMeta> = courses.state.value.courses.flatMap { c ->
        c.modules.flatMap { m ->
            m.lessons.map { l ->
                app.obsilearn.data.VideoMeta(
                    id = l.id, title = l.title, author = c.title, description = m.title,
                    link = "obsilearn://lesson/" + l.id, image = c.cover, course = c.title, module = m.title,
                    durationSec = l.duration, published = app.obsilearn.data.publishedDate(l.published),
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
            // Courses and library are read off the main thread at start: wait, so nothing is written from an empty list.
            courses.awaitLoaded(); library.awaitLoaded()
            runCatching { moveOldNotesOnce() }
            // What Obsidian or another phone changed while the app was closed comes in before the first write,
            // also when the app starts with no screen (the player, a widget, a save in the background).
            if (learn.value.progressNotes) runCatching { pullNow() }
            kotlinx.coroutines.flow.combine(library.videos, player.state.map { it.playing }.distinctUntilChanged(), learn.state, rounds.state) { v: List<app.obsilearn.data.SavedVideo>, playing: Boolean, l: app.obsilearn.data.LearnSettings, _: Any -> Triple(v, playing, l) }
                .debounce(2500L)
                .collect { (videos, playing, l) ->
                    if (!l.progressNotes) return@collect
                    val byId = videos.associateBy { it.meta.id }
                    val all = courses.courses
                    // Listed once for the whole pass, and only when some note needs writing.
                    val notes by lazy { app.obsilearn.data.ProgressNotes.folder(this@ObsiLearnApp, settings.value, notesFolder(), true, all) }
                    val playingId = player.state.value.let { if (it.playing) it.videoId else null }
                    // Ticks and places the notes had that the app did not: the library takes them too.
                    val taken = HashMap<String, app.obsilearn.data.ProgressNotes.Mark>()
                    var failed = false
                    var later = false
                    for (c in all) {
                        val sig = c.lessons.joinToString(",") { les ->
                            val v = byId[les.id]
                            (if (v?.done == true) "x" else "") + ((v?.positionSec ?: 0.0) / 10).toInt() + "/" + (v?.highlights?.size ?: 0)
                        } + c.title + "/r" + rounds.of(c.id).let { it.current.toString() + ":" + it.watches.values.sumOf { w -> w.size } }
                        if (written[c.id] == sig) continue
                        // While it plays, only a lesson that just got done is worth a write.
                        val before = written[c.id]
                        if (playing && before != null && before.count { it == 'x' } == sig.count { it == 'x' }) continue
                        val folder = notes
                        if (folder == null) { failed = app.obsi.core.obsidian.VaultNotes.hasVault(settings.value); break }
                        when (folder.write(c, byId, rounds.of(c.id), playingId) { taken.putAll(it) }) {
                            app.obsilearn.data.ProgressNotes.Folder.Wrote.Ok -> written[c.id] = sig
                            app.obsilearn.data.ProgressNotes.Folder.Wrote.Later -> later = true
                            app.obsilearn.data.ProgressNotes.Folder.Wrote.Failed -> failed = true
                        }
                    }
                    if (taken.isNotEmpty()) library.editEach(taken.mapValues { (_, m) -> { v: app.obsilearn.data.SavedVideo -> app.obsilearn.data.ProgressNotes.take(v, m) } })
                    // A note in a newer round (another phone started the course again): a pull takes it in first.
                    if (later) runCatching { pullNow() }
                    if (failed) noteWriteFailed(notes?.unreadable)
                }
        }
    }

    private var toldNoteFailure = false

    /** A course note could not be written. Said once per run of the app, plainly, with what to do. Never silent. */
    private suspend fun noteWriteFailed(unreadable: String?) {
        if (toldNoteFailure) return
        toldNoteFailure = true
        val lost = app.obsi.core.obsidian.VaultNotes.access(this, settings.value) == app.obsi.core.obsidian.VaultNotes.Access.Lost
        val msg = when {
            lost -> "ObsiLearn lost access to your vault, so course notes are not saved. Pick its folder again: Settings › Obsidian."
            unreadable != null -> "Left the note \"$unreadable\" as it is: its lesson lines are gone. Move your text out of it to let ObsiLearn write it again."
            else -> "Could not save course notes to your vault. Check Settings › Obsidian."
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            android.widget.Toast.makeText(this@ObsiLearnApp, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** Reads every course note in the vault and takes what another phone did there. Runs when the app comes back. */
    fun pullProgressNotes() {
        if (!learn.value.progressNotes) return
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { pullNow() } }
    }

    private val pulling = kotlinx.coroutines.sync.Mutex()

    private suspend fun pullNow(): Unit = pulling.withLock {
        run {
            val byId = library.videos.value.associateBy { it.meta.id }
            val all = courses.courses
            val notes = app.obsilearn.data.ProgressNotes.folder(this@ObsiLearnApp, settings.value, notesFolder(), false, all) ?: return@run
            // Every change of the pass, written to the library at once.
            val edits = HashMap<String, (app.obsilearn.data.SavedVideo) -> app.obsilearn.data.SavedVideo>()
            for (c in all) {
                val text = notes.read(c) ?: continue
                // Rounds: an older note's ticks belong to a round that is over. A newer one means another phone started again.
                val noteRound = app.obsilearn.data.ProgressNotes.round(text)
                val here = rounds.of(c.id).current
                if (noteRound < here) continue
                if (noteRound > here) {
                    rounds.catchUp(c.id, noteRound, c.lessons.count { byId[it.id]?.done == true }, c.lessons.size)
                    c.lessons.forEach { les -> edits[les.id] = { it.copy(doneAt = 0L, positionSec = 0.0) } }
                    continue
                }
                val changes = app.obsilearn.data.ProgressNotes.merge(app.obsilearn.data.ProgressNotes.parse(text), byId)
                for ((id, m) in changes) {
                    // The lesson playing now keeps its own place.
                    if (player.state.value.videoId == id && player.state.value.playing) continue
                    edits[id] = { v -> app.obsilearn.data.ProgressNotes.take(v, m) }
                }
            }
            library.editEach(edits)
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
        // One fetch of a file at a time: reading a course for search and opening its file share the part file.
        synchronized(fetching.computeIfAbsent(f.name) { Any() }) {
            if (!f.exists() || f.length() == 0L) {
                val input = if (uri.startsWith("content:")) contentResolver.openInputStream(android.net.Uri.parse(uri)) ?: error("The file is gone.")
                else courses.open(sourceId, uri)
                val tmp = java.io.File(dir, f.name + ".part")
                try {
                    input.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                    app.obsilearn.data.FileCache.move(tmp, f)
                } finally { tmp.delete() }
                // The cache stays under its size: the files opened longest ago go.
                app.obsilearn.data.FileCache.trim(dir, keep = f)
            } else f.setLastModified(System.currentTimeMillis())
        }
        return f
    }
    private val fetching = java.util.concurrent.ConcurrentHashMap<String, Any>()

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
    fun fileDoc(meta: app.obsilearn.data.VideoMeta): app.obsi.core.data.TranscriptDoc? = fileBuilt(meta)?.doc

    /** A file's text laid out for the reader, or null. */
    fun fileBuilt(meta: app.obsilearn.data.VideoMeta): app.obsi.core.data.ArticleDoc.Built? = runCatching {
        val sourceId = courses.find(meta.parent)?.first?.sourceId.orEmpty()
        val f = localFile(sourceId, meta.file)
        val ext = meta.ext.ifBlank { app.obsilearn.ui.DocNav.ext(meta.file) }
        val out = app.obsilearn.data.DocText.build(f, ext, java.io.File(cacheDir, "pdf-pictures"), learn.state.value.cleanPdf) { src ->
            runCatching { android.net.Uri.fromFile(localFile(sourceId, app.obsilearn.data.DocText.resolve(meta.file, src))).toString() }.getOrNull()
        }
        app.obsilearn.data.DocText.article(out!!.html, meta.title).takeIf { it.doc.words.isNotEmpty() }
    }.onFailure { android.util.Log.w("ObsiLearn", "file text failed", it) }.getOrNull()

    /** What the voice reads for a file, for Read aloud's saved audio. Null for a lesson or a file with no text. */
    suspend fun listenDoc(id: String): app.obsi.core.speech.ListenDoc? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val meta = library.get(id)?.meta?.takeIf { it.isFile } ?: return@withContext null
        fileBuilt(meta)?.let { app.obsi.core.speech.ListenSkip.ofArticle(id, meta.title, meta.course.ifBlank { meta.author }, it) }
    }

    fun fileItem(lessonId: String, uri: String, title: String, ext: String): String? {
        val meta = fileMeta(lessonId, uri, title, ext) ?: return null
        if (library.get(meta.id) == null) library.sync(listOf(meta))
        return meta.id
    }

    private fun fileMeta(lessonId: String, uri: String, title: String, ext: String): app.obsilearn.data.VideoMeta? {
        val (c, m, l) = courses.find(lessonId) ?: return null
        val id = fileId(lessonId, uri)
        return app.obsilearn.data.VideoMeta(
            id = id, title = title.ifBlank { l.title }, author = c.title, description = l.title,
            link = "obsilearn://file/$id", image = c.cover, course = c.title, module = m.title,
            parent = lessonId, file = uri, ext = ext,
        )
    }

    /** Where a highlight is, for people: a time in a lesson, or how far in for a file. */
    fun placeOf(id: String, at: Double): String = app.obsilearn.data.placeLabel(library.get(id)?.meta, at)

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
        // Every lesson's files, and each module's loose files under the lesson that holds them.
        val files = c.lessons.flatMap { l -> c.filesOf(l.id).map { l to it } }.distinctBy { it.second.first }
        if (files.isEmpty()) { done("This course has no files to read."); return }
        _indexing.value = _indexing.value + (courseId to 0f)
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            var ok = 0
            // Every file gets its item with one write, and the word counts are written once at the end.
            val fresh = files.mapNotNull { (l, f) -> fileMeta(l.id, f.first, f.second, f.third)?.takeIf { library.get(it.id) == null } }
            if (fresh.isNotEmpty()) library.sync(fresh)
            val counts = HashMap<String, Int>()
            files.forEachIndexed { i, (l, f) ->
                val (uri, title, ext) = f
                runCatching {
                    val id = fileId(l.id, uri)
                    if (library.get(id) == null) return@runCatching
                    if (textIndex.has(id)) { ok++; return@runCatching }
                    val local = localFile(c.sourceId, uri)
                    val out = app.obsilearn.data.DocText.build(local, ext, cleanPdf = learn.state.value.cleanPdf) ?: return@runCatching
                    val built = app.obsilearn.data.DocText.article(out.html, title)
                    if (built.doc.words.isEmpty()) return@runCatching
                    textIndex.putFile(id, built.doc.words.map { w -> built.doc.text.substring(w.charStart, w.charEnd) })
                    counts[id] = built.doc.words.size
                    ok++
                }
                _indexing.value = _indexing.value + (courseId to (i + 1f) / files.size)
            }
            if (counts.isNotEmpty()) library.editAll(counts.keys) { it.copy(meta = it.meta.copy(words = counts[it.meta.id] ?: it.meta.words)) }
            _indexing.value = _indexing.value - courseId
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                done(if (ok == files.size) "All ${files.size} files can be searched now." else "$ok of ${files.size} files can be searched now. The rest have no text that can be read.")
            }
        }
    }

    /** What went wrong, in words a person can act on. */
    fun explain(e: Throwable?, sourceId: String = ""): String = e?.let { SourceErrors.say(it, courses.source(sourceId)) } ?: "Something went wrong. Try again."

    /** True when the item has a video or sound to play: not a file, not a reading lesson. */
    fun playable(id: String): Boolean = courses.find(id)?.third?.media?.isNotBlank() == true

    /** The lesson after this one in its course, or null at the end. */
    fun nextLesson(id: String): app.obsilearn.data.Lesson? {
        val c = courses.find(id)?.first ?: return null
        val all = c.lessons
        val i = all.indexOfFirst { it.id == id }
        return if (i < 0) null else all.getOrNull(i + 1)
    }

    /**
     * Settings › Courses and transcripts › Save the next lessons: keeps the two lessons after [id] on the phone,
     * quietly, and only on Wi-Fi (whatever Wi-Fi only says), so it never spends mobile data by itself.
     */
    fun saveAhead(id: String) {
        if (!learn.value.saveAhead || app.obsi.core.data.Network.paysForData(this)) return
        val c = courses.find(id)?.first ?: return
        if (inPrivateFolder(c)) return
        val ids = app.obsilearn.data.SaveAhead.pick(c.lessons, id, { library.get(it)?.done == true }, { offline.has(it) || it in offline.progress.value })
        if (ids.isEmpty()) return
        // The same kind of copy as this lesson's own, else the full video.
        offline.saveAll(ids, audioOnly = offline.mode(id) == "audio", quiet = true)
    }

    /**
     * Settings › Courses and transcripts › Clear watched saves: once a day, lessons finished over a week ago
     * come off the phone. What the last clear took goes for good first; this clear's lessons wait aside, so
     * the notice's Undo puts them back at once.
     */
    fun tidyWatched(now: Long = System.currentTimeMillis()) {
        val l = learn.value
        if (!l.tidySaves || now - l.tidiedAt < 20L * 60 * 60 * 1000) return
        learn.update { it.copy(tidiedAt = now) }
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            offline.purgeHeld()
            val keep = buildSet {
                player.state.value.videoId?.let { add(it) }
                addAll(queue.ids.value)
                addAll(app.obsilearn.ui.privateLessonIds(this@ObsiLearnApp))
            }
            val due = app.obsilearn.data.TidySaves.due(offline.saved.value.keys, library.videos.value.associateBy { it.meta.id }, keep, now)
            if (due.isEmpty()) return@launch
            val (taken, mb) = offline.hold(due)
            if (taken.isEmpty()) return@launch
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                app.obsilearn.ui.CourseNotice.post(app.obsilearn.data.TidySaves.said(taken.size, mb)) { offline.unhold(taken) }
            }
            // The Undo notice is long gone by then: what it could have put back goes for good (Undo moved it back if tapped).
            kotlinx.coroutines.delay(2L * 60 * 1000)
            offline.purgeHeld(taken)
        }
    }

    /**
     * Lessons held aside for an Undo never stay longer than they must: at app start, whatever was held over a day
     * ago (an app stopped before its purge); and everything held, as soon as Clear watched saves is off.
     */
    private fun watchHeldSaves() {
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            offline.purgeHeld(olderThanMs = 24L * 60 * 60 * 1000)
            learn.state.map { it.tidySaves }.distinctUntilChanged().collect { on -> if (!on) offline.purgeHeld() }
        }
    }

    /**
     * Where a lesson starts when you go back to it: the start once done, else your place, a few seconds back
     * after a break (Settings › Courses and transcripts › Start a little back).
     */
    fun startOf(v: app.obsilearn.data.SavedVideo, now: Long = System.currentTimeMillis()): Double {
        val at = when {
            v.done -> 0.0
            learn.value.pickUpBack -> app.obsi.core.player.PickUp.startSec(v.resumeSec, v.playedAt, now, v.meta.id)
            else -> v.resumeSec
        }
        // Never inside the intro a show skips. A start at 0 is left to the skip, which says so with Undo.
        return PodcastSmarts.startPast(trimOf(v.meta.id), at)
    }

    /** The intro and outro a show skips, for one of its episodes. Null for a course lesson or a show with none. */
    fun trimOf(lessonId: String): app.obsilearn.data.ShowTrim? {
        val trims = learn.value.podcastTrim
        if (trims.isEmpty()) return null
        return courses.find(lessonId)?.first?.id?.let { trims[it] }?.takeIf { !it.isOff }
    }

    /** The parts of an episode its show skips. Its length from the feed, or from playing it before. */
    private fun podcastSkips(id: String): List<app.obsi.core.player.SkipPart> {
        val trim = trimOf(id) ?: return emptyList()
        val lesson = courses.find(id)?.third
        val dur = maxOf(lesson?.duration ?: 0, library.get(id)?.meta?.durationSec ?: 0).toDouble()
        return PodcastSmarts.skipParts(trim, dur)
    }

    /**
     * Episodes whose chapters are settled since the app started: saved, or the server answered with a file that
     * has none (a broken file is not asked again). A read cut off (no signal) is not settled: the next play asks.
     */
    private val chaptersTried = java.util.Collections.synchronizedSet(HashSet<String>())
    /** Episodes whose chapters file is being read now, so two plays at once ask once. */
    private val chaptersReading = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Reads an episode's chapters file once, when it has one and the episode has no chapters yet. */
    private fun feedChapters(id: String) {
        val url = courses.find(id)?.third?.chapters?.takeIf { it.startsWith("http") } ?: return
        if (library.get(id)?.chapters?.isNotEmpty() == true || id in chaptersTried || !chaptersReading.add(id)) return
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                // Null when no answer came; else what the server's file holds (nothing for a missing or broken one).
                val found = runCatching {
                    val req = okhttp3.Request.Builder().url(url).header("User-Agent", "ObsiLearn").build()
                    courses.http.newCall(req).execute().use { r -> if (r.isSuccessful) PodcastSmarts.parseChapters(r.body?.string().orEmpty()) else emptyList() }
                }.getOrNull() ?: return@launch
                if (found.size >= 2) {
                    val saved = runCatching { library.edit(id) { v -> if (v.chapters.isEmpty()) v.copy(chapters = found) else v } }.isSuccess
                    if (saved) chaptersTried.add(id)
                } else chaptersTried.add(id)
            } finally {
                chaptersReading.remove(id)
            }
        }
    }

    /** The lesson before this one in its course, or null at the start. */
    fun prevLesson(id: String): app.obsilearn.data.Lesson? {
        val c = courses.find(id)?.first ?: return null
        return app.obsilearn.data.LessonSteps.step(c.lessons, id, -1) { it.id }
    }

    /** What plays by itself after [id]: the next lesson in the course you have not done. */
    private fun nextToPlay(id: String): app.obsilearn.data.Lesson? {
        val c = courses.find(id)?.first ?: return null
        return app.obsilearn.data.CourseLists.nextNotDone(c.lessons, id) { library.get(it)?.done == true }
    }

    /** A reading lesson that is next after the lesson that just ended. The lesson screen offers to open it. */
    val nextReading = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Plays the next lesson in the course when the one playing ends, or points at the next reading lesson. */
    /** What plays after [current]: your queue first, then the next lesson in the course. Null for a reading or nothing. */
    fun upcoming(current: String): PlayerHost.Upcoming? {
        val queued = queue.ids.value.filter { it != current && playable(it) }
        queued.asSequence().mapNotNull { library.get(it) }.firstOrNull()?.let { v ->
            return PlayerHost.Upcoming(v.meta.id, v.meta.title, v.meta.author, startOf(v))
        }
        if (queued.isNotEmpty()) return null
        if (!learn.value.autoNext) return null
        val n = nextToPlay(current) ?: return null
        if (n.media.isBlank()) return null
        val v = library.get(n.id) ?: return null
        return PlayerHost.Upcoming(n.id, v.meta.title, v.meta.author, startOf(v))
    }

    private fun playNextInCourse(endedId: String) {
        if (!learn.value.autoNext) return
        val n = nextToPlay(endedId) ?: return
        if (n.media.isBlank()) { nextReading.value = n.id; return }
        val v = library.get(n.id) ?: return
        player.load(n.id, v.meta.title, v.meta.author, startOf(v), force = true)
        advanced.tryEmit(n.id)
    }

    /** Goes up when a course picture was fetched, so the cards look again. */
    val coverStamp = kotlinx.coroutines.flow.MutableStateFlow(0)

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
                // Tell the cards to look again. Not by changing the course: that would write every course and sync every lesson.
                coverStamp.value = coverStamp.value + 1
            }.onFailure { f.delete() }
        }
        return null
    }

    /** Adds a video link or file as a lesson in "Links", and returns the lesson id. */
    suspend fun addLink(link: String): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        // A link shared in at a cold start: the links you have must be read first, or this one would replace them.
        courses.awaitLoaded()
        val sid = "links"
        val kept = keepLink(link.trim())
        val s = courses.source(sid)
        val lines = (s?.uri.orEmpty().lines().filter { it.isNotBlank() } + kept).distinct()
        courses.addSource(app.obsilearn.data.Source(sid, "links", "Links", lines.joinToString("\n"), addedAt = s?.addedAt ?: System.currentTimeMillis()))
        // Off the screen's thread: a scan that waits must never freeze the app.
        runCatching { courses.scan(sid) }
        app.obsilearn.data.Layout.id(sid, kept)
    }

    /**
     * Several video or audio files shared in at once (from a file app, a chat, a download manager) become one new
     * course, in the order of their names, named from what the names share. Each file is kept, or copied into the
     * app when the app that sent it allows only a short look. Then the course opens.
     */
    fun addSharedCourse(uris: List<String>) {
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            courses.awaitLoaded()
            val files = uris.distinct().map { u ->
                val uri = android.net.Uri.parse(u)
                val name = runCatching {
                    contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                }.getOrNull() ?: uri.lastPathSegment.orEmpty()
                Triple(u, name, runCatching { contentResolver.getType(uri) }.getOrNull())
            }
            val playable = SharedCourse.ordered(files.filter { SharedCourse.playable(it.second, it.third) }) { it.second }
            val left = files.size - playable.size
            if (playable.isEmpty()) {
                say(if (files.size == 1) "That file does not play. Share video or audio files." else "None of those files play. Share video or audio files.")
                return@launch
            }
            val today = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date())
            val title = SharedCourse.name(playable.map { it.second }, "Shared $today")
            val job = Jobs.start(this@ObsiLearnApp, "share-in", "Adding $title", "Adding ${playable.size} files")
            val kept = playable.mapIndexed { i, f ->
                job.step("Adding file ${i + 1} of ${playable.size}", i, playable.size)
                keepLink(f.first)
            }
            val sid = "links-" + System.currentTimeMillis().toString(36)
            courses.addSource(Source(sid, "links", title, kept.joinToString("\n"), addedAt = System.currentTimeMillis()))
            runCatching { courses.scan(sid) }
            job.done(if (left > 0) "Added ${playable.size} lessons. Left out $left that do not play." else "Added ${playable.size} lessons")
            openCourseAsk.value = Layout.id(sid, "")
        }
    }

    private fun say(text: String) = android.os.Handler(android.os.Looper.getMainLooper()).post {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show()
    }

    /**
     * A video opened or shared from a file app may be read only for a moment. Keep the right to read it for
     * good when the app that sent it allows that; else copy the file into the app, so it still plays later.
     */
    private fun keepLink(link: String): String {
        if (!link.startsWith("content:")) return link
        val uri = android.net.Uri.parse(link)
        val kept = runCatching { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess
        if (kept) return link
        return runCatching {
            val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }.orEmpty()
                .replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "video.mp4" }
            val dir = java.io.File(filesDir, "links").also { it.mkdirs() }
            val to = java.io.File(dir, app.obsilearn.data.Layout.id(link).take(8) + "-" + name)
            if (to.length() == 0L) {
                val tmp = java.io.File(dir, to.name + ".part")
                try {
                    (contentResolver.openInputStream(uri) ?: error("The file is gone.")).use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                    app.obsilearn.data.FileCache.move(tmp, to)
                } finally { tmp.delete() }
            }
            android.net.Uri.fromFile(to).toString()
        }.getOrDefault(link)
    }

    /** Sources read again quietly this run of the app, so opening it twice does not read them twice. */
    private val quietlyRead = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Reads again, in the background and four at a time, each source that is stale and reachable. Errors show on Sources. */
    fun refreshStale() {
        // At a cold start the sources are still being read: look once they are.
        if (!courses.loaded.value) { appScope.launch { courses.awaitLoaded(); refreshStale() }; return }
        val now = System.currentTimeMillis()
        val net = runCatching { SourceErrors.network?.invoke() }.getOrNull()
        val stale = app.obsilearn.data.SourceRules.stale(courses.state.value.sources, { s -> maxOf(courses.lastRead(s.id), quietlyRead[s.id] ?: 0L) }, now, net)
            .filter { it.id !in courses.scanning.value }
        if (stale.isEmpty()) return
        stale.forEach { quietlyRead[it.id] = now }
        val ids = stale.mapTo(HashSet()) { it.id }
        appScope.launch { courses.scanAll(skip = { it.id !in ids }) }
    }

    @Volatile private var feedsReadAt = 0L

    /** New episodes for every show, at most every ten minutes, in the app's own scope so leaving the tab does not stop it. */
    fun refreshFeeds(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - feedsReadAt < 10 * 60_000L) return
        feedsReadAt = now
        appScope.launch {
            val failed = courses.scanAll(skip = { it.kind != "feed" })
            // All failed (no network): try again next time the tab opens.
            if (failed.isNotEmpty() && failed.size == courses.state.value.sources.count { it.kind == "feed" }) feedsReadAt = 0L
        }
    }

    /** Reads a source again and tells you how it went. */
    fun rescan(sourceId: String, done: (String) -> Unit = {}) {
        appScope.launch {
            val msg = runCatching { courses.scan(sourceId) }.fold(
                { n -> if (n == 0) "No lessons found there." else if (n == 1) "Found 1 course." else "Found $n courses." },
                { e -> SourceErrors.say(e, courses.source(sourceId)) },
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

    /** Done by hand. A finished video has no place in the queue. It is not counted as a finish in the stats. */
    fun setDone(id: String, done: Boolean) = setDone(listOf(id), done)

    /** Many lessons done or not done at once, with one write. Only a real watch or read counts in the stats. */
    fun setDone(ids: Collection<String>, done: Boolean) {
        if (ids.isEmpty()) return
        val set = ids.toHashSet()
        val now = System.currentTimeMillis()
        library.editAll(set) { if (done) (if (it.done) it else it.copy(doneAt = now)) else it.copy(doneAt = 0L) }
        if (done) {
            ids.forEach { queue.remove(it) }
            leavePlaylists(set)
        }
    }

    /** A lesson was watched or read to the end: done, and one more watch in its course's history. */
    fun finished(id: String) {
        if (library.get(id)?.done == false) app.obsi.core.data.Activity.log(this).finished()
        markWatched(id)
        courses.find(id)?.first?.let { rounds.recordWatch(it.id, id) }
    }

    /**
     * A file was read to the end: one more read, and it is done, so it leaves "Learning now".
     * The first time counts as a finish in the stats.
     */
    fun fileRead(id: String) {
        val was = library.get(id) ?: return
        if (!was.done) app.obsi.core.data.Activity.log(this).finished()
        val now = System.currentTimeMillis()
        library.edit(id) { it.copy(reads = it.reads + 1, doneAt = if (it.done) it.doneAt else now) }
        // The main file of a reading lesson read to the end: the lesson is read too, so the course moves on.
        courses.find(was.meta.parent)?.third
            ?.takeIf { it.media.isBlank() && was.meta.file.isNotBlank() && app.obsilearn.data.mainFileOf(it) == was.meta.file }
            ?.let { l -> if (library.get(l.id)?.done != true) { setDone(l.id, true); finished(l.id) } }
    }

    /** Starts the course again: every lesson not done and back at the start. The round before is kept. */
    fun startNewRound(courseId: String) {
        val c = courses.courses.firstOrNull { it.id == courseId } ?: return
        val done = c.lessons.count { library.get(it.id)?.done == true }
        rounds.startNew(courseId, done, c.lessons.size)
        val now = System.currentTimeMillis()
        library.editAll(c.lessons.mapTo(HashSet()) { it.id }) { it.copy(doneAt = 0L, positionSec = 0.0, playedAt = now) }
    }

    /** A video was watched to the end. It counts as done, and leaves every playlist that is set to drop watched videos. */
    fun markWatched(id: String) {
        library.edit(id) { if (it.done) it else it.copy(doneAt = System.currentTimeMillis()) }
        leavePlaylists(setOf(id))
    }

    private fun leavePlaylists(ids: Set<String>) {
        for (p in playlists.all.value) {
            if (!p.removeWhenWatched) continue
            for (id in p.videoIds.filter { it in ids }) {
                playlists.removeVideo(p.id, id)
                // An imported playlist hides its videos from the library. Let this one go there.
                if (library.get(id)?.playlistId == p.id) library.edit(id) { it.copy(playlistId = "") }
            }
        }
    }

    /** Every lesson is in the library already. True when the lesson is known. */
    suspend fun addToLibrary(id: String): Boolean = library.get(id) != null

    /** Starts the next queued video. Skips ids that are no longer in the library. */
    fun playNextInQueue() {
        while (true) {
            val id = queue.pop() ?: return
            val v = library.get(id) ?: continue
            // A reading lesson or a file has nothing to play.
            if (!playable(id)) continue
            // Starts where you stopped, like opening it yourself.
            player.load(id, v.meta.title, v.meta.author, startOf(v), force = true)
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

    // ---------- the home-screen widgets (the work is in obsi-core) ----------

    /** The lessons Home lists under "Learning now", the one playing too. */
    override suspend fun recent(context: android.content.Context, n: Int) = shownLessons()
        .filter { it.playlistId.isEmpty() && !it.done && it.positionSec > 5 && it.resumeSec > 0.0 }
        .sortedByDescending { maxOf(it.playedAt, it.updatedAt) }.take(n)
        .map { ContinueText.timed(it.meta.id, it.meta.title, it.positionSec, it.meta.durationSec.toDouble(), lastAt = maxOf(it.playedAt, it.updatedAt)) }

    override fun reviewDeck() = reviews.widgetDeck(shownLessons()) { it.meta.title }

    /** Review is the daily habit here: first in the app icon's menu, "12 cards waiting", at your usual review hour. */
    override val reviewAtUsualHour = true

    // ---------- the shade: Lesson done, What stuck?, Add to note ----------

    /**
     * "Lesson done · <lesson>" when a lesson ended, nothing else started playing (Play next lessons off, a
     * reading lesson next, the end of the course, or the sleep timer) and you are away from the app.
     * "What stuck?" takes a note into the lesson; "Next lesson" plays the next one (works on the lock screen),
     * or opens it when it is a reading. Never for a private course.
     */
    private fun lessonDoneNotice(endedId: String) {
        if (app.obsi.core.notify.NoticeKit.appOnShow()) return
        if (player.state.value.videoId != endedId && player.state.value.videoId != null) return
        if (endedId in app.obsilearn.ui.privateLessonIds(this)) return
        val v = library.get(endedId) ?: return
        val next = nextToPlay(endedId)?.takeIf { library.get(it.id) != null }
        val nextAct = next?.let { n ->
            if (n.media.isBlank()) app.obsi.core.notify.NoticeAct(KIND_NEXT, n.id, label = "Next lesson", open = app.obsi.core.notify.ObsiNotify.openItem(this, n.id))
            else app.obsi.core.notify.NoticeAct(KIND_NEXT, n.id, label = "Next lesson", onLock = true)
        }
        // Said a new way each time (Settings › Notifications › Wording); the lock screen keeps "Lesson done".
        val full = app.obsi.core.notify.NoticeRules.itemTitle(v.meta.title, false, "Lesson done")
        val said = app.obsi.core.notify.ObsiWords.say(
            this, app.obsi.core.notify.NoticePools.LESSON_DONE, app.obsi.core.notify.NoticePools.lessonDone,
            app.obsi.core.notify.NoticePools.item(v.meta.title, full, next?.takeIf { it.id !in app.obsilearn.ui.privateLessonIds(this) }?.let { library.get(it.id)?.meta?.title }),
        )
        app.obsi.core.notify.ItemNotices.post(
            this,
            app.obsi.core.notify.ItemNotice(
                id = app.obsi.core.notify.NoticeIds.DONE,
                tag = endedId,
                title = said?.title ?: "Lesson done",
                text = said?.text ?: full,
                lockTitle = "Lesson done",
                open = app.obsi.core.notify.ObsiNotify.openItem(this, endedId),
                reply = app.obsi.core.notify.NoticeReply(KIND_STUCK, endedId, label = "What stuck?", hint = "One thing to remember"),
                acts = listOfNotNull(nextAct),
            ),
        )
    }

    /**
     * A note typed under "Lesson done" (at the lesson's end) or shared in with "Add to note" (at the place you
     * are): a note with no words highlighted, which goes into the lesson's Obsidian note like any other.
     */
    override suspend fun noticeReply(context: android.content.Context, kind: String, item: String, ref: String, text: String): String? {
        if (kind != KIND_STUCK && kind != app.obsi.core.notify.AddToNoteActivity.KIND_SHARE) return null
        library.awaitLoaded()
        val v = library.get(item) ?: return null
        val playing = player.state.value.takeIf { it.videoId == item }?.positionSec
        val at = when {
            kind == KIND_STUCK -> v.meta.durationSec.toDouble().takeIf { it > 0 } ?: v.positionSec
            else -> playing ?: v.positionSec
        }.coerceAtLeast(0.0)
        val note = app.obsi.core.data.Highlight(
            java.util.UUID.randomUUID().toString(), at, at, "", text.trim(), settings.value.highlightColor, createdAt = System.currentTimeMillis(),
        )
        library.edit(item) { it.copy(highlights = it.highlights + note) }
        return "Note saved"
    }

    /** "Next lesson" under "Lesson done": plays it from where you stopped, like opening it yourself. */
    override suspend fun noticeAct(context: android.content.Context, kind: String, item: String, ref: String): Boolean {
        if (kind != KIND_NEXT) return false
        library.awaitLoaded()
        if (!playable(item)) return false
        val v = library.get(item) ?: return false
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            player.load(item, v.meta.title, v.meta.author, startOf(v), force = true)
            advanced.tryEmit(item)
        }
        return true
    }

    /** "Add to note" goes to the lesson playing now, else the one you had open last. */
    override suspend fun noteTarget(context: android.content.Context): app.obsi.core.notify.NoteTarget? {
        val shown = shownLessons()
        val id = player.state.value.videoId?.takeIf { p -> shown.any { it.meta.id == p } }
            ?: shown.maxByOrNull { maxOf(it.playedAt, it.updatedAt) }?.meta?.id
            ?: return null
        val v = shown.firstOrNull { it.meta.id == id } ?: return null
        return app.obsi.core.notify.NoteTarget(v.meta.id, v.meta.title)
    }

    // ---------- the shared player's service and lock screen ----------

    override val playerAppName = "ObsiLearn"

    override val lockHost by lazy { app.obsilearn.ui.AppLockHost(this) }

    /** The "Now playing" home-screen widget drives the shared player. */
    override val widgetPlayer by lazy { app.obsi.core.widget.MediaWidgetPlayer(this) }

    override fun nowPlayingIntent(context: android.content.Context): android.content.Intent =
        android.content.Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_NOW_PLAYING, true)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** A headset or the media card after Android closed the app: the last lesson that plays, not a file you read. */
    override fun resumeItem(): PlayerHost.Upcoming? =
        shownLessons().filter { it.playedAt > 0 && !it.done && !it.meta.isFile && playable(it.meta.id) }.maxByOrNull { it.playedAt }
            ?.let { PlayerHost.Upcoming(it.meta.id, it.meta.title, it.meta.author, it.resumeSec) }

    /** Settings › Export: highlights, lessons and files, and podcasts. */
    override fun exportChoices(): List<app.obsi.core.ui.ExportChoice> {
        val ex = app.obsi.core.data.Export
        val all = library.videos.value
        val marked = all.filter { it.highlights.isNotEmpty() }
        val lessons = all.filter { !it.meta.isFile }
        val files = all.filter { it.meta.isFile }
        val feeds = courses.state.value.sources.filter { it.kind == "feed" }
        return buildList {
            add(app.obsi.core.ui.ExportChoice("hl", "Highlights", "ObsiLearn highlights", count = marked.sumOf { it.highlights.size }, title = "Highlights", highlights = { marked.map(::exportSource) }))
            add(app.obsi.core.ui.ExportChoice("lessons", "Lessons", "ObsiLearn lessons", count = lessons.size, title = "Lessons", rows = { lessons.map(::exportRow) }))
            if (files.isNotEmpty()) add(app.obsi.core.ui.ExportChoice("files", "Files", "ObsiLearn files", count = files.size, title = "Files", rows = { files.map(::exportRow) }))
            if (feeds.isNotEmpty()) add(app.obsi.core.ui.ExportChoice(
                "feeds", "Podcasts", "ObsiLearn podcasts", formats = listOf(app.obsi.core.data.Export.Format.Opml) + ex.Formats, count = feeds.size, title = "Podcasts",
                rows = { feeds.map { app.obsi.core.data.Export.Row(title = it.name.ifBlank { it.uri }, url = it.uri, added = it.addedAt) } },
                // OPML is made here; the other formats come from the rows.
                build = { ex.opml(feeds.map { it.name.ifBlank { it.uri } to it.uri }, "ObsiLearn podcasts") },
            ))
        }
    }

    private fun exportSource(v: app.obsilearn.data.SavedVideo) = app.obsi.core.data.Export.Source(
        v.meta.title, v.meta.course.ifBlank { v.meta.author }, v.meta.url, v.highlights,
        place = { h -> placeOf(v.meta.id, h.startSec) },
    )

    private fun exportRow(v: app.obsilearn.data.SavedVideo) = app.obsi.core.data.Export.Row(
        title = v.meta.title, author = v.meta.course.ifBlank { v.meta.author }, url = v.meta.url, site = v.meta.module,
        kind = if (v.meta.isFile) v.meta.ext.uppercase() else "Lesson",
        added = v.addedAt, done = v.done, progress = (v.fraction() * 100).toInt(),
        tags = v.tags, lists = playlists.all.value.filter { v.meta.id in it.videoIds }.map { it.title },
        highlights = v.highlights.size,
    )

    @androidx.compose.runtime.Composable
    override fun IconPicker() = app.obsilearn.ui.AppIconPicker()

    /** Every highlight, for the other Obsi apps to show. */

    // ---------- Settings › Private ----------

    /** Lessons and files without those of private courses: for widgets, other Obsi apps, review. */
    /** For other apps, widgets and the media button: waits for the library file at a cold start, so none of them sees an empty library. */
    private fun shownLessons() = library.loadedVideos().withoutPrivateLessons(this)

    override fun privateItems(): List<app.obsi.core.lock.PrivateItem> {
        val all = courses.state.value.courses
        fun item(c: app.obsilearn.data.Course): app.obsi.core.lock.PrivateItem {
            val podcast = isFeed(c)
            val n = c.lessons.size
            return app.obsi.core.lock.PrivateItem(
                "course", c.id, c.title, if (podcast) "Podcasts" else "Courses",
                "$n ${if (podcast) "episode" else "lesson"}${if (n == 1) "" else "s"}", c.cover,
            )
        }
        val items = all.filter { app.obsi.core.lock.PrivateMarks.isPrivate("course", it.id) }.map(::item)
        // A private folder shows with everything in it, which opens from here.
        val folders = app.obsi.core.lock.PrivateMarks.ids(FolderTree.KIND).mapNotNull { id ->
            val space = id.substringBefore('|')
            val path = id.substringAfter('|')
            if (space != "courses" && space != "podcasts" || FolderTree.clean(path).isEmpty()) return@mapNotNull null
            val podcasts = space == "podcasts"
            val inside = all.filter { isFeed(it) == podcasts && it.folder.isNotBlank() && FolderTree.isIn(it.folder, path) }
            app.obsi.core.lock.PrivateItem(
                FolderTree.KIND, id, FolderTree.name(path), "Folders",
                subtitle = listOf(if (podcasts) "Podcasts" else "Courses", FolderTree.label(0, inside.size, if (podcasts) "podcast" else "course", if (podcasts) "podcasts" else "courses")).joinToString(" · "),
                children = inside.map(::item), opens = false,
            )
        }
        return items + folders
    }

    /** This app's answer when another Obsi app searches. */
    private fun hitFor(h: app.obsilearn.data.Hit, kind: String) = app.obsi.core.share.SharedHit(
        app = app.obsi.core.ObsiApp.Learn, kind = kind, title = h.title, subtitle = h.subtitle, snippet = h.snippet.orEmpty(),
        itemId = h.videoId, at = if (kind == "item") "" else h.sec.toString(), score = h.score,
        color = if (kind == "highlight") app.obsi.core.data.HighlightColors.getOrNull(h.color)?.ui ?: 0 else 0,
    )

    private fun sharedHighlights(): List<app.obsi.core.share.SharedHighlight> =
        shownLessons().flatMap { v -> v.highlights.map { h -> shared(v, h) } }

    private fun shared(v: app.obsilearn.data.SavedVideo, h: app.obsi.core.data.Highlight) = app.obsi.core.share.SharedHighlight(
        app = app.obsi.core.ObsiApp.Learn, itemId = v.meta.id, itemTitle = v.meta.title, text = h.text, note = h.note,
        color = HighlightColors.getOrNull(h.color)?.ui ?: 0xFFF2C14E, at = h.startSec.toString(),
        place = v.meta.course.ifBlank { v.meta.author } + " · " + placeOf(v.meta.id, h.startSec), created = h.createdAt.takeIf { it > 0 } ?: v.addedAt, tags = h.tags, key = h.id, about = h.about, headline = h.headline,
    )

    private fun seedFromBundledClipperSettings() {
        if (settings.value.templates.isNotEmpty()) return
        runCatching {
            val text = assets.open("default_clipper_settings.json").bufferedReader().use { it.readText() }
            settings.update { app.obsi.core.obsidian.BundledTemplates.apply(text, it) }
        }
    }
}

/** The kinds of the "Lesson done" note and button. */
private const val KIND_STUCK = "stuck"
private const val KIND_NEXT = "next-lesson"
