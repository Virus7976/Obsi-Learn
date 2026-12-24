package app.obsilearn.ui
import app.obsi.core.export.AnalyzeState
import app.obsi.core.export.rememberAnalyzeState
import app.obsi.core.phone.Haptics
import app.obsi.core.time.TimeClient
import app.obsi.core.ui.HighlightNoteBar
import app.obsi.core.ui.ColourPicker
import app.obsi.core.ui.TagIdeasRow
import app.obsi.core.data.Transcripts
import app.obsi.core.R as CoreR

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.ui.focus.focusRequester
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import app.obsi.core.ui.DrawerMenu
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.displayCutout
import app.obsi.core.ui.MenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.obsilearn.R
import app.obsi.core.data.Chapter
import app.obsi.core.data.Highlight
import app.obsi.core.data.HighlightColors
import app.obsi.core.data.Highlights
import app.obsilearn.data.SavedVideo
import app.obsi.core.data.TranscriptDoc
import app.obsi.core.obsidian.Template
import app.obsi.core.player.PlayerHost
import app.obsi.core.player.NextUp
import app.obsi.core.player.NextUpCard
import app.obsilearn.data.PodcastSmarts
import app.obsilearn.data.NoteTime
import app.obsilearn.data.StudySheet
import app.obsilearn.data.placeLabel
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.obsi.core.player.PlayerRules
import app.obsi.core.player.PlayerState
import app.obsi.core.player.PlaybackSheet
import app.obsi.core.player.ReaderHeader
import app.obsi.core.player.ReaderStage
import app.obsi.core.player.StageTheme
import app.obsi.core.player.rememberStageScheme
import app.obsi.core.player.rememberVideoStage
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Speed
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import app.obsi.core.player.QuickHighlight
import app.obsi.core.ai.Ai
import app.obsi.core.data.Line
import app.obsilearn.data.LessonSteps
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious

private enum class Status { Loading, Ready, Failed }

/** The last lesson's transcript and its laid-out text, held in memory only. One lesson at a time. */
private object ReaderMemory {
    var videoId: String? = null
    var transcript: TranscriptData? = null
    var made: Pair<String, Long>? = null
    var docOf: TranscriptData? = null
    var docKey: List<Any?>? = null
    var doc: TranscriptDoc? = null

    /** The text built for this very transcript with these settings, if it is the one kept. */
    fun docFor(t: TranscriptData?, key: List<Any?>): TranscriptDoc? = doc.takeIf { t != null && t === docOf && key == docKey }
}

@Composable
fun ReaderScreen(videoId: String, onBack: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.state.collectAsState()
    // Only this lesson's own changes redraw the screen, not every change in the library.
    val videoState = remember(videoId) {
        app.library.videos.map { l -> l.firstOrNull { it.meta.id == videoId } }.distinctUntilChanged()
    }.collectAsState(app.library.get(videoId))
    val video = videoState.value
    if (video == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val ps = app.player.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    // A small "Added to queue" or "Playing next" from the lesson's menu, with Undo.
    QueueAddedHost(app.queue, snackbar)
    // A show's intro or outro was skipped (the show's menu > Skip intro and outro): say so, with Undo to hear it.
    val skippedPart by app.player.skipped.collectAsState()
    LaunchedEffect(skippedPart) {
        val s = skippedPart ?: return@LaunchedEffect
        if (s.id != videoId || System.currentTimeMillis() - s.at > 5_000) { app.player.skipSeen(s); return@LaunchedEffect }
        val r = snackbar.showSnackbar(PodcastSmarts.notice(s.part.kind), actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Short)
        if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) app.player.undoSkip(s) else app.player.skipSeen(s)
    }

    // Read from the phone off the main thread: a long transcript takes a while to decode.
    // Coming back to the same lesson (from one of its files, or its course) shows the transcript at once.
    var transcript by remember(videoId) { mutableStateOf(ReaderMemory.transcript.takeIf { ReaderMemory.videoId == videoId }) }
    var status by remember(videoId) { mutableStateOf(if (transcript != null) Status.Ready else Status.Loading) }
    LaunchedEffect(videoId, transcript) {
        transcript?.let { ReaderMemory.videoId = videoId; ReaderMemory.transcript = it }
    }
    var failure by remember(videoId) { mutableStateOf<String?>(null) }
    var retry by remember(videoId) { mutableIntStateOf(0) }

    var showSave by remember { mutableStateOf(false) }
    var showHighlights by remember { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    // Speed, sleep timer and loop, in one sheet.
    var showPlayback by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var headerHidden by remember { mutableStateOf(false) }
    // The player folds into one row while you read, so the text gets the screen. Both stay as you left them.
    var collapsed by androidx.compose.runtime.saveable.rememberSaveable(videoId) { mutableStateOf(false) }
    // Pinned: the big picture stays while you scroll.
    var pinned by androidx.compose.runtime.saveable.rememberSaveable(videoId) { mutableStateOf(false) }
    val pulled = remember { intArrayOf(0) }
    val foldAfter = with(LocalDensity.current) { 48.dp.roundToPx() }
    // Full screen reading: no top row, player, bottom bar, status bar or navigation bar.
    var immersive by remember { mutableStateOf(false) }
    // Full screen watching (core ReaderStage): upright the transcript stays under the video, sideways the picture
    // fills the screen and the transcript is a side panel. It follows the phone's Auto-rotate.
    val stage = rememberVideoStage(videoId)
    // The app is a small window: only the picture shows.
    val inPip by Pip.on.collectAsState()
    DisposableEffect(Unit) { Pip.lessonShowing = true; onDispose { Pip.lessonShowing = false } }
    androidx.activity.compose.BackHandler(enabled = immersive) { immersive = false }
    androidx.activity.compose.BackHandler(enabled = stage.full) { stage.back() }
    val activity = remember(ctx) {
        var c: android.content.Context = ctx
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        c as? android.app.Activity
    }
    val barsOff = immersive || stage.full || inPip
    // The picture takes the whole screen: full screen watching, or the small window.
    val pictureOnly = stage.pictureOnly || inPip
    androidx.compose.runtime.DisposableEffect(barsOff) {
        val window = activity?.window
        val controller = window?.let { androidx.core.view.WindowInsetsControllerCompat(it, it.decorView) }
        if (barsOff) {
            controller?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        // Asked once, the first time a lesson opens. After that it is the phone's settings.
        if (Build.VERSION.SDK_INT >= 33 && !app.learn.value.askedNotify &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            app.learn.update { it.copy(askedNotify = true) }
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Start the audio right away. The transcript can arrive later.
    LaunchedEffect(videoId) {
        // A highlight picked in search starts at that highlight, even near the end.
        val start = app.pendingSeek.value?.takeIf { it.first == videoId }?.second ?: app.startOf(video).takeIf { !video.done } ?: video.resumeSec
        app.player.load(videoId, video.meta.title, video.meta.author, start)
    }

    // The transcript: one made in the app, else the subtitle file next to the video.
    LaunchedEffect(videoId, retry) {
        if (transcript != null) return@LaunchedEffect
        status = Status.Loading
        withContext(Dispatchers.IO) { app.library.loadTranscript(videoId) }?.let { transcript = it; status = Status.Ready; return@LaunchedEffect }
        val found = withContext(Dispatchers.IO) {
            runCatching {
                val (course, _, lesson) = app.courses.find(videoId) ?: return@runCatching null
                if (lesson.subs.isBlank()) null
                else Transcripts.parseAny(app.courses.readText(course.sourceId, lesson.subs)).takeIf { it.cues.isNotEmpty() }
            }
        }
        val data = found.getOrNull()
        if (data != null) {
            app.library.saveTranscript(videoId, data)
            transcript = data
            status = Status.Ready
        } else {
            failure = found.exceptionOrNull()?.let { "Could not read the subtitle file. " + app.explain(it, app.courses.find(videoId)?.first?.sourceId.orEmpty()) }
                ?: "A transcript lets you highlight what was said."
            status = Status.Failed
        }
    }
    // A transcript made in the background shows up as soon as it is ready. So does one made again or refined.
    val madeAt by app.transcriber.madeAt.collectAsState()
    val madeHere = madeAt[videoId]
    LaunchedEffect(madeHere) {
        // Already read since it was made: coming back to the lesson does not read it again.
        if (madeHere == null || ReaderMemory.made == videoId to madeHere) return@LaunchedEffect
        withContext(Dispatchers.IO) { app.library.loadTranscript(videoId) }?.let { transcript = it; status = Status.Ready }
        ReaderMemory.made = videoId to madeHere
    }

    // Playback keeps its own place while it runs. This catches a seek made while paused.
    DisposableEffect(videoId) { onDispose { app.player.savePosition() } }

    val playing by remember { derivedStateOf { ps.value.playing } }
    DisposableEffect(settings.keepScreenOn, playing) {
        view.keepScreenOn = settings.keepScreenOn && playing
        onDispose { view.keepScreenOn = false }
    }

    // The transcript as one block of text, built off the main thread.
    // The last one built is kept, so coming back to the lesson does not lay the whole text out again.
    val docKey = listOf(settings.lineLength, settings.showTimestamps, settings.showSpeakers, video.chapters)
    val doc by produceState(ReaderMemory.docFor(transcript, docKey), transcript, settings.lineLength, settings.showTimestamps, settings.showSpeakers, video.chapters) {
        val t = transcript
        value = ReaderMemory.docFor(t, docKey) ?: withContext(Dispatchers.Default) {
            t?.let { TranscriptDoc.build(it.cues, video.chapters, settings.lineLength, settings.showTimestamps, speakers = settings.showSpeakers) }
        }?.also { d -> ReaderMemory.docOf = t; ReaderMemory.docKey = docKey; ReaderMemory.doc = d }
    }
    // The names you gave the voices in this lesson, and the speaker mark being named.
    val speakerStore = remember { SpeakerNames.get(ctx) }
    val allSpeakers by speakerStore.state.collectAsState()
    val speakers = allSpeakers[videoId].orEmpty()
    var namingTurn by remember(videoId) { mutableStateOf(-1) }
    val colors = remember(doc, video.highlights) { doc?.let { Highlights.colorByWord(it.words, video.highlights) } }
    val noted = remember(doc, video.highlights) { doc?.let { Highlights.notedRuns(it.words, video.highlights) } }
    val runs = remember(doc, video.highlights) { doc?.let { Highlights.runs(it.words, video.highlights) } }
    val activeWord by remember(doc) { derivedStateOf { doc?.wordAtTime(ps.value.positionSec) ?: -1 } }
    val playerError by remember { derivedStateOf { ps.value.error } }
    val canWatch by remember { derivedStateOf { ps.value.canWatch } }
    val activeChapter by remember(video.chapters) {
        derivedStateOf { video.chapters.indexOfLast { it.start <= ps.value.positionSec + 0.5 } }
    }

    val scheme = rememberStageScheme(stage)
    val density = LocalDensity.current
    val darkText = scheme.onSurface.toArgb()
    val readerTypeface = remember(settings.readerFont, settings.customFontPath) {
        when (settings.readerFont) {
            "sans" -> ResourcesCompat.getFont(ctx, CoreR.font.atkinson_regular)
            "system" -> Typeface.DEFAULT
            "custom" -> customTypeface(settings.customFontPath) ?: ResourcesCompat.getFont(ctx, CoreR.font.newsreader)
            else -> ResourcesCompat.getFont(ctx, CoreR.font.newsreader)
        }
    }
    val style = ReaderStyle(
        textColor = darkText,
        mutedColor = scheme.onSurfaceVariant.toArgb(),
        accent = scheme.primary.toArgb(),
        sizeSp = settings.readerFontSize,
        lineMult = settings.lineHeight,
        typeface = readerTypeface,
        highlightAlpha = if (scheme.background.luminanceApprox() < 0.5f) 0.30f else 0.55f,
        holdSelects = settings.holdSelects,
        maxWidthPx = with(density) { (settings.maxWidth * settings.readerFontSize).dp.roundToPx() },
        highlighterOn = settings.highlighterEnabled,
    )

    var tview by remember { mutableStateOf<TranscriptView?>(null) }
    LaunchedEffect(playerError) {
        if (playerError != null) {
            app.updates.checkSoon()
            // In full screen there is no room for what went wrong, so the screen comes back to say it.
            if (stage.full) stage.leave()
        }
    }
    // "Show the video" is a setting. Otherwise the reader is listen-only and has no picture.
    var videoAsked by remember(videoId) { mutableStateOf(false) }
    // Coming back to a video that already plays must not restart it just to show the picture.
    val alreadyPlaying = remember(videoId) { app.player.state.value.videoId == videoId && app.player.exo.mediaItemCount > 0 }
    LaunchedEffect(canWatch) {
        if (!videoAsked && canWatch) {
            videoAsked = true
            if (!alreadyPlaying && settings.pinPlayer && !ps.value.videoOn) app.player.setVideo(true)
        }
    }
    // Find in this video. Searches only this transcript, nothing else.
    var searching by remember(videoId) { mutableStateOf(false) }
    var query by remember(videoId) { mutableStateOf("") }
    var matchCount by remember(videoId) { mutableIntStateOf(0) }
    var matchAt by remember(videoId) { mutableIntStateOf(-1) }
    LaunchedEffect(searching) {
        tview?.searching = searching
        if (!searching) { tview?.clearSearch(); query = ""; matchCount = 0; matchAt = -1 }
    }
    var away by remember { mutableStateOf(false) }
    var editingId by remember(videoId) { mutableStateOf<String?>(null) }
    // Look up, Translate and Search on picked words.
    val textTools = rememberTextTools()
    var noteFocused by remember(videoId) { mutableStateOf(false) }
    // The highlight just made, so its note can open with the keyboard up (Settings > Highlights).
    var justMade by remember(videoId) { mutableStateOf<String?>(null) }
    // Near the end of the transcript: the next lesson shows.
    var atEnd by remember(videoId) { mutableStateOf(false) }
    LaunchedEffect(settings.autoScroll) { if (!settings.autoScroll) away = false }
    // The spoken word changes several times a second. It goes straight to the text view, so this
    // whole screen does not redraw for it.
    LaunchedEffect(tview, doc, settings.autoScroll) {
        androidx.compose.runtime.snapshotFlow { activeWord }.collect { w ->
            tview?.setActive(w)
            if (settings.autoScroll) tview?.follow(w)
        }
    }
    androidx.activity.compose.BackHandler(enabled = searching) { searching = false }
    androidx.activity.compose.BackHandler(enabled = editingId != null) { editingId = null }
    // Working on a highlight: stay where you are, and offer the Sync button.
    LaunchedEffect(editingId) {
        if (editingId != null) tview?.pauseFollow()
        else { noteFocused = false; tview?.stopResize() }
    }
    // The note bar takes room from the text. Keep the marked words in view above it.
    LaunchedEffect(editingId) {
        val id = editingId ?: return@LaunchedEffect
        val w = video.highlights.firstOrNull { it.id == id }?.w0 ?: return@LaunchedEffect
        // The bar and the keyboard take a moment to settle, so look again until the marked words are clear of them.
        repeat(3) {
            delay(380)
            val tv = tview ?: return@LaunchedEffect
            if (w >= 0 && !tv.isComfortable(w)) { tv.scrollToWord(w); tv.pauseFollow() }
        }
    }
    // Playback waits only while you are in the note box, not every time a highlight is made.
    var pausedForNote by remember { mutableStateOf(false) }
    val typing = editingId != null && noteFocused
    // A pinned video stays big. Making a highlight or a note never folds the video.
    LaunchedEffect(searching) { if (searching && !pinned) collapsed = true }
    LaunchedEffect(typing) {
        if (typing) {
            if (settings.pauseWhileNoting && app.player.state.value.playing) { app.player.pause(); pausedForNote = true }
        } else if (pausedForNote) {
            pausedForNote = false
            app.player.play()
        }
    }
    DisposableEffect(Unit) { onDispose { if (pausedForNote) app.player.play() } }

    // A tap on a far word loses your place. For a few seconds there is a way back.
    var jumpedFrom by remember(videoId) { mutableStateOf<Double?>(null) }
    LaunchedEffect(jumpedFrom) { if (jumpedFrom != null) { delay(7000); jumpedFrom = null } }
    fun noteJump(to: Double) {
        val now = app.player.state.value.positionSec
        if (kotlin.math.abs(to - now) > 30) jumpedFrom = now
    }

    fun seek(sec: Double) {
        noteJump(sec)
        app.player.seekTo(sec)
        app.player.play()
    }

    val pictureOn by remember { derivedStateOf { ps.value.videoOn } }
    LaunchedEffect(pictureOn) { if (!pictureOn && stage.full) stage.leave() }

    // The lessons before and after this one in its course, for Previous and Next in the menu.
    val nav = LocalNav.current
    val prevHere = remember(videoId) { app.prevLesson(videoId) }
    val nextHere = remember(videoId) { app.nextLesson(videoId) }
    // A keyboard on a tablet or Chromebook: the keys of the big video sites. ? lists them.
    var showKeys by remember { mutableStateOf(false) }
    MediaKeys.Listen { a ->
        val mine = ps.value.videoId == videoId
        when (a) {
            MediaKeys.Action.Toggle -> if (mine) app.player.toggle() else app.player.load(videoId, video.meta.title, video.meta.author, app.startOf(video), force = true)
            is MediaKeys.Action.Skip -> if (mine) app.player.skip(a.sec)
            is MediaKeys.Action.Jump -> if (mine) ps.value.durationSec.takeIf { it > 0 }?.let { app.player.seekTo(it * a.fraction) }
            is MediaKeys.Action.Speed -> if (mine) app.player.setSpeed(MediaKeys.stepSpeed(ps.value.speed, a.faster))
            MediaKeys.Action.Next -> nextHere?.let { nav.openVideo(it.id) }
            MediaKeys.Action.Previous -> prevHere?.let { nav.openVideo(it.id) }
            MediaKeys.Action.FullScreen -> if (pictureOn) stage.toggle()
            MediaKeys.Action.Help -> showKeys = true
        }
    }
    if (showKeys) MediaKeys.HelpDialog { showKeys = false }
    // A reading lesson waiting after an ended lesson belongs to that lesson's screen only.
    DisposableEffect(videoId) {
        onDispose { if (app.nextReading.value != null && app.nextReading.value == nextHere?.id) app.nextReading.value = null }
    }

    // Mark this moment: the sentence being said is kept, and its note opens with the keyboard up.
    var markedNow by remember(videoId) { mutableStateOf<String?>(null) }
    fun markNow() {
        if (app.player.state.value.videoId != videoId) { scope.launch { snackbar.showSnackbar("Play this lesson first.") }; return }
        val before = app.library.get(videoId)?.highlights?.mapTo(HashSet()) { it.id }.orEmpty()
        val said = QuickHighlight.run(app.lockHost)
        val now = app.library.get(videoId)?.highlights.orEmpty()
        val h = now.firstOrNull { it.id !in before } ?: Highlights.at(now, activeWord)
        if (h == null) { scope.launch { snackbar.showSnackbar(said) }; return }
        // A light tick: the moment is kept, eyes can stay on the lesson.
        Haptics.start(view)
        markedNow = h.id
        editingId = h.id
        if (h.w0 >= 0) tview?.let { tv -> tv.post { tv.startResize(h.id, h.w0..h.w1) } }
    }

    // In full screen, the line being said shows over the picture. Laid out off the main thread, only when needed.
    val captionLines by produceState<List<Line>>(emptyList(), transcript, stage.full) {
        val t = transcript
        value = if (stage.full && t != null) withContext(Dispatchers.Default) { Transcripts.toLines(t.cues, 0, emptyList()) } else emptyList()
    }
    val captionNow: (() -> String?)? = remember(captionLines) {
        if (captionLines.isEmpty()) null else ({ LessonSteps.captionAt(captionLines, ps.value.positionSec) })
    }

    // The way back to what plays lives on the play button as a small badge (and on the full screen button
    // in text only), never as a pill over the text.
    // It only offers Back to now when the spoken word is out of sight. Scrolled away, but still looking at it, there is nothing to go back to.
    var wordOffScreen by remember { mutableStateOf(true) }
    LaunchedEffect(away) {
        while (away) {
            wordOffScreen = tview?.isVisible(activeWord)?.not() ?: true
            delay(250)
        }
    }
    val offerNow = away && wordOffScreen && settings.autoScroll && editingId == null && !pictureOnly
    var lastJump by remember { mutableStateOf(0.0) }
    jumpedFrom?.let { lastJump = it }
    val backTo: BackTo? = when {
        offerNow -> BackTo("Back to now", Icons.Rounded.MyLocation) { tview?.resync(activeWord); away = false }
        jumpedFrom != null && editingId == null && !pictureOnly -> BackTo("Back to ${Transcripts.formatTime(lastJump)}", Icons.Rounded.Replay) {
            val to = lastJump
            jumpedFrom = null
            app.player.seekTo(to)
            doc?.wordAtTime(to)?.takeIf { it >= 0 }?.let { tview?.resync(it) }
        }
        else -> null
    }

    // The pills bar: in the reader, and under the transcript in upright full screen.
    val barShown = !headerHidden && !immersive && !inPip && editingId == null && (!stage.full || stage.textBelow)
    StageTheme(stage) { Box(Modifier.fillMaxSize()) {
        ReaderStage(stage, app.player, Modifier.fillMaxSize(), pictureOnly = inPip, turnToFull = !immersive, top = {
            Spacer(Modifier.height(if (immersive) 28.dp else if (stage.full || inPip) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()))
            val noPicture by remember { derivedStateOf { ps.value.noPicture } }
            LaunchedEffect(noPicture) { if (noPicture) snackbar.showSnackbar("This lesson has sound only.") }
            val courseName = remember(videoId) { app.courses.find(videoId)?.first?.title.orEmpty() }
            // ⋮ › Analyze…: with AI set up and words or highlights to read. A ring on ⋮ when one is ready to review.
            val analyze = rememberAnalyzeState(
                "learn:$videoId", video.meta.title.ifBlank { "Lesson" },
                available = !transcript?.cues.isNullOrEmpty() || video.highlights.any { it.text.isNotBlank() || it.note.isNotBlank() },
            )
            if (!immersive) ReaderHeader(
                title = video.meta.title, author = video.meta.author, thumb = video.meta.thumb, ps = ps, host = app.player,
                collapsed = collapsed, onExpand = { collapsed = false }, onBack = { if (stage.full) stage.back() else onBack() },
                searching = searching, onFind = { searching = !searching },
                pinned = pinned, onPin = { pinned = !pinned; if (pinned) collapsed = false },
                chapters = video.chapters,
                onJump = { noteJump(it); app.player.seekTo(it) },
                full = stage.full || inPip, onFull = { collapsed = false; stage.toggle() }, stage = stage,
                menuOpen = menu, onMenu = { menu = it },
                caption = captionNow,
                bare = inPip,
                // ObsiTime: now and then what you track slides out of ⋮; while a lesson plays it may offer
                // "Track Learning/<course>?" once. Nothing when ObsiTime is not on the phone.
                timeSuggest = if (playing) TimeClient.suggestion("Learning", courseName.ifBlank { video.meta.title }, null) else null,
                peekBusy = searching || editingId != null,
                backTo = backTo,
                menuRing = analyze == AnalyzeState.Ready,
            ) {
                // Quick buttons you pick, then one row per group. See LessonMenu.kt.
                val watching = ps.value.videoOn
                val loopWhole by app.player.loop.collectAsState()
                val loopPart by app.player.abLoop.collectAsState()
                val sleepAt by app.player.sleepAt.collectAsState()
                val aiOn by Ai.usable.collectAsState()
                val quick = listOfNotNull(
                    QuickAction("find", "Find", Icons.Rounded.Search, on = searching) { menu = false; searching = true },
                    QuickAction("follow", "Follow", Icons.Rounded.MyLocation, on = settings.autoScroll) { app.settings.update { it.copy(autoScroll = !it.autoScroll) } },
                    QuickAction("text", "Text only", Icons.Rounded.Fullscreen) { menu = false; if (stage.full) stage.leave(); immersive = true },
                    QuickAction(
                        "listen", if (watching) "Listen" else "Video", if (watching) Icons.Rounded.Headphones else Icons.Rounded.Videocam,
                        enabled = watching || !ps.value.noPicture,
                    ) { menu = false; app.player.setVideo(!watching) },
                    QuickAction("done", "Done", Icons.Rounded.TaskAlt, on = video.done) { if (!video.done) Haptics.stop(view); app.setDone(videoId, !video.done) },
                    // AI only shows when an AI is set up and working.
                    if (aiOn) QuickAction("refine", "Refine", Icons.Rounded.AutoFixHigh, enabled = transcript != null) { menu = false; app.transcriber.refine(videoId) } else null,
                    QuickAction("note", "Note", Icons.Rounded.Sell) { menu = false; showActions = true },
                    QuickAction("about", "About", Icons.Rounded.Description) { menu = false; showAbout = true },
                    QuickAction("speed", "Speed", Icons.Rounded.Speed) { menu = false; showPlayback = true },
                    QuickAction("sleep", "Sleep", Icons.Rounded.Bedtime, on = sleepAt != 0L) { menu = false; showPlayback = true },
                    QuickAction("loop", "Loop", Icons.Rounded.Repeat, on = loopWhole || loopPart != null) { if (app.player.looping) app.player.loopOff() else app.player.setLoop(true) },
                    QuickAction("mark", "Mark", Icons.Rounded.BookmarkAdd, rowLabel = "Mark this moment") { menu = false; markNow() },
                    QuickAction("prev", "Previous", Icons.Rounded.SkipPrevious, enabled = prevHere != null, rowLabel = "Previous lesson") {
                        menu = false; prevHere?.let { nav.openVideo(it.id) }
                    },
                    QuickAction("next", "Next", Icons.Rounded.SkipNext, enabled = nextHere != null, rowLabel = "Next lesson") {
                        menu = false; app.nextReading.value = null; nextHere?.let { nav.openVideo(it.id) }
                    },
                )
                LessonMenuItems(
                    videoId = videoId, done = video.done, hasTranscript = transcript != null, quick = quick,
                    // Always in reach, as rows, when not picked for the top.
                    always = listOfNotNull("mark", "prev".takeIf { prevHere != null }, "next".takeIf { nextHere != null }),
                    close = { menu = false }, onAbout = { showAbout = true }, onActions = { showActions = true },
                    onPlayback = { showPlayback = true },
                    openFile = { uri, title, ext -> openFile(ctx, app, videoId, uri, title, ext) },
                    analyze = analyze,
                )
            }

        }, body = {
            if (searching && !immersive) {
                FindBar(
                    query = query,
                    count = matchCount,
                    at = matchAt,
                    onQuery = {
                        query = it
                        matchCount = tview?.search(it) ?: 0
                        matchAt = if (matchCount > 0) 0 else -1
                    },
                    onStep = { d -> tview?.goToMatch(matchAt + d)?.let { matchAt = it } },
                    onClose = { searching = false },
                )
            }

            // The lesson's page and files, in sight under the video, not only in the menu.
            if (!immersive && !collapsed && !stage.full) {
                val lessonHere = remember(videoId) { app.courses.find(videoId)?.third }
                LessonFilesRow(videoId, lessonHere, Modifier.padding(vertical = 6.dp))
            }

            playerError?.let { e ->
                if (!immersive) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(e, color = scheme.error, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { app.player.retry() }, shapes = ButtonDefaults.shapes()) { Text("Try again") }
                    }
                }
            }

            // The long transcript is laid out only after the screen has slid in. Doing both at once made it stutter.
            var settled by remember(videoId) { mutableStateOf(false) }
            LaunchedEffect(videoId) { delay(380); settled = true }
            val fade by androidx.compose.animation.core.animateFloatAsState(if (settled) 1f else 0f, androidx.compose.animation.core.tween(220), label = "transcriptFade")
            // The text stops above the phone's own buttons, so nothing is read through them.
            Box(Modifier.weight(1f).fillMaxWidth().then(if (barsOff || editingId != null) Modifier else Modifier.navigationBarsPadding()).clipToBounds().graphicsLayer { alpha = fade }) {
                val d = doc
                if (d != null && settled) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { c ->
                            TranscriptView(c).also { tv ->
                                tview = tv
                            }
                        },
                        update = { tv ->
                            tv.onSeek = { sec -> seek(sec) }
                            tv.playable = true
                            // A stray tap must not lose your place. Hold a word and pick Play here instead.
                            tv.tapPlays = settings.tapWordToPlay
                            tv.onScrollDelta = { atEnd = tv.progress() > 0.97f }
                            // Only your own finger folds the player and hides the bar. Follow-along scrolling leaves them alone.
                            tv.onUserScroll = { dy, atTop ->
                                if (dy > 6) headerHidden = true else if (dy < -6) headerHidden = false
                                if (atTop) { collapsed = false; pulled[0] = 0 }
                                else if (dy > 0 && !pinned) { pulled[0] += dy; if (pulled[0] > foldAfter) collapsed = true }
                                else pulled[0] = 0
                            }
                            tv.currentColor = settings.highlightColor
                            tv.onAway = { away = it && settings.autoScroll }
                            tv.onTapWord = { w ->
                                val h = Highlights.at(video.highlights, w)
                                when {
                                    // Tapping a highlight opens it with handles on its ends, ready to drag.
                                    h != null -> { editingId = h.id; tv.startResize(h.id, h.w0..h.w1); true }
                                    // A tap beside it puts it away.
                                    editingId != null -> { editingId = null; true }
                                    // In full screen a stray tap must not jump the audio.
                                    else -> immersive
                                }
                            }
                            textTools.attach(tv) { q -> searching = true; query = q; matchCount = tv.search(q); matchAt = if (matchCount > 0) 0 else -1 }
                            tv.onPaint = { a, b, color ->
                                val next = Highlights.apply(video.highlights, d.words, { x, y -> TranscriptTurns.text(d, x, y, speakers) }, a, b, color, settings.highlightStyle)
                                app.library.edit(videoId) { it.copy(highlights = next) }
                                app.settings.update { s -> s.copy(highlightColor = color) }
                                // open the note bar on the highlight that was just made, with handles on it
                                val made = next.firstOrNull { it.w0 == minOf(a, b) && it.w1 == maxOf(a, b) }
                                editingId = made?.id
                                justMade = made?.id
                                if (made != null) tv.post { tv.startResize(made.id, made.w0..made.w1) }
                            }
                            tv.onResize = { id, a, b ->
                                app.library.edit(videoId) { it.copy(highlights = Highlights.resize(it.highlights, d.words, { x, y -> TranscriptTurns.text(d, x, y, speakers) }, id, a, b)) }
                            }
                            tv.onErase = { a, b ->
                                app.library.edit(videoId) { it.copy(highlights = Highlights.erase(it.highlights, d.words, d::plainText, a, b)) }
                            }
                            tv.bind(d, style)
                            tv.onSpeakerHold = { t -> namingTurn = t }
                            tv.speakerNames = speakers
                            colors?.let { tv.applyHighlights(it, runs.orEmpty()) }
                            noted?.let { tv.applyNotes(it) }
                            tv.setActive(androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { activeWord })
                        },
                    )
                } else if (status == Status.Failed) {
                    SongNotes(
                        video, failure, now = { ps.value.positionSec }, onSeek = { seek(it) }, onRetry = { retry++ },
                        onDeleted = { h ->
                            scope.undoNotice(snackbar, "Note deleted") { app.library.edit(videoId) { v -> v.copy(highlights = v.highlights + h) } }
                        },
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                }
                // The last seconds of this lesson: "Next lesson in 5", when something plays next by itself. A tap
                // stops after this lesson (the sleep timer's "end of this one"); Go on takes that back.
                val sleepAtNow by app.player.sleepAt.collectAsState()
                val countdown by remember(videoId) {
                    derivedStateOf {
                        val p = ps.value
                        if (p.videoId != videoId) null
                        else NextUp.secondsLeft(p.positionSec, p.durationSec, p.speed)?.takeIf { NextUp.showing(p.playing, it, p.durationSec) }
                    }
                }
                val counting = countdown != null
                val upNextHere = remember(videoId, counting) { if (counting) app.upcoming(videoId) else null }
                androidx.compose.animation.AnimatedVisibility(
                    visible = counting && upNextHere != null && editingId == null && !searching,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                    enter = androidx.compose.animation.slideInVertically { it } + fadeIn(),
                    exit = androidx.compose.animation.slideOutVertically { it } + fadeOut(),
                ) {
                    // Kept while it slides away, so the card does not go blank on its way out.
                    var shownLeft by remember { mutableIntStateOf(NextUp.WINDOW_SEC) }
                    var shownTitle by remember { mutableStateOf("") }
                    var shownNoun by remember { mutableStateOf("lesson") }
                    countdown?.let { shownLeft = it }
                    upNextHere?.let { u ->
                        shownTitle = u.title
                        shownNoun = app.courses.find(u.id)?.first?.let { c -> if (isPodcast(app, c)) "episode" else "lesson" } ?: "lesson"
                    }
                    NextUpCard(
                        left = shownLeft, title = shownTitle, noun = shownNoun, stopped = NextUp.stopped(sleepAtNow),
                        onStop = { Haptics.stop(view); app.player.setSleep(PlayerHost.SLEEP_AT_END) },
                        onGoOn = { app.player.setSleep(0) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                // At the end of the transcript, or when the lesson has ended: the next lesson, video or reading.
                val ended by remember { derivedStateOf { ps.value.ended } }
                val nextReading by app.nextReading.collectAsState()
                androidx.compose.animation.AnimatedVisibility(
                    visible = (atEnd || ended || (nextReading != null && nextReading == nextHere?.id)) && editingId == null && !searching &&
                        !(counting && upNextHere != null),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                    enter = androidx.compose.animation.slideInVertically { it } + fadeIn(),
                    exit = androidx.compose.animation.slideOutVertically { it } + fadeOut(),
                ) { NextLessonCard(videoId, markDone = false, Modifier.fillMaxWidth()) }
            }
            // Hold a speaker mark: name that voice, for every turn it takes.
            doc?.let { d ->
                if (namingTurn >= 0) SpeakerNamePick(
                    videoId, d, namingTurn, "", video.meta.course.ifBlank { video.meta.author }, video.meta.title, video.meta.description,
                    onDismiss = { namingTurn = -1 },
                )
            }
            // Note bar for the highlight just made, or the one that was tapped.
            val editing = video.highlights.firstOrNull { it.id == editingId }
            // Tags and links come from the vault you save to.
            val noteVault = settings.linkedVault(settings.vault) ?: settings.vaultFolders.keys.firstOrNull()
            // Counted off the main thread, when a note bar opens: it reads every highlight in the library.
            val tagPool by produceState(emptyList<String>(), editingId != null, noteVault) {
                if (editingId == null) return@produceState
                value = withContext(Dispatchers.Default) {
                    app.library.videos.value.flatMap { v -> v.highlights.flatMap { it.tags } }
                        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } +
                        (noteVault?.let { app.vaults.indexes.value[it]?.tags?.keys }.orEmpty())
                }
            }
            AnimatedVisibility(
                visible = editing != null,
                enter = androidx.compose.animation.expandVertically(spring(1f, 500f)) + fadeIn(),
                exit = androidx.compose.animation.shrinkVertically(spring(1f, 500f)) + fadeOut(),
            ) {
                var last by remember { mutableStateOf(editing) }
                if (editing != null) last = editing
                last?.let { h ->
                    HighlightNoteBar(
                        itemId = videoId,
                        h = h,
                        focusNow = ((settings.noteAfterHighlight && h.id == justMade) || h.id == markedNow) && h.note.isBlank(),
                        onNote = { text -> app.library.edit(videoId) { v -> v.copy(highlights = v.highlights.map { if (it.id == h.id) it.copy(note = text) else it }) } },
                        tags = h.tags,
                        onTags = { t -> app.library.edit(videoId) { v -> v.copy(highlights = v.highlights.map { if (it.id == h.id) it.copy(tags = t) else it }) } },
                        vault = noteVault,
                        suggestTags = tagPool,
                        onTyping = { noteFocused = it },
                        onColor = { c ->
                            app.library.edit(videoId) { v -> v.copy(highlights = v.highlights.map { if (it.id == h.id) it.copy(color = c) else it }) }
                            app.settings.update { it.copy(highlightColor = c) } // the next highlight starts with this colour
                        },
                        onStyle = { st ->
                            app.library.edit(videoId) { v -> v.copy(highlights = v.highlights.map { if (it.id == h.id) it.copy(style = st) else it }) }
                            app.settings.update { it.copy(highlightStyle = st) }
                        },
                        onDelete = {
                            editingId = null
                            app.library.edit(videoId) { v -> v.copy(highlights = v.highlights.filterNot { it.id == h.id }) }
                            scope.undoNotice(snackbar, "Highlight deleted") { app.library.edit(videoId) { v -> v.copy(highlights = v.highlights + h) } }
                        },
                        onPlay = { seek(h.startSec) },
                        onClose = { editingId = null },
                        reviews = app.reviews,
                        emptyLabel = "Note at ${Transcripts.formatTime(h.startSec)}",
                    )
                }
            }
        })

        // Bottom bar: only what you need while reading. It slides away when you scroll down
        // and comes back when you scroll up. The chapter you are in is its middle button.
        AnimatedVisibility(
            visible = barShown,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = androidx.compose.animation.slideInVertically(spring(1f, 500f)) { it },
            exit = androidx.compose.animation.slideOutVertically(spring(1f, 500f)) { it },
        ) {
            Surface(modifier = Modifier.fillMaxWidth(), color = scheme.surfaceContainer) {
                Row(
                    Modifier.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Hold Highlights to mark the moment being said, without opening the menu.
                    TextButton(onClick = { showHighlights = true }, modifier = Modifier.onHold("Mark this moment") { markNow() }) {
                        Icon(Icons.Rounded.BorderColor, "Highlights", Modifier.size(20.dp), tint = scheme.tertiary)
                        if (video.highlights.isNotEmpty()) {
                            Spacer(Modifier.width(6.dp))
                            Text("${video.highlights.size}", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                        }
                    }
                    val chapter = video.chapters.getOrNull(activeChapter)
                    // Swipe the chapter sideways to step: left for the next chapter, right for this one's start or the one before.
                    fun stepChapter(dir: Int) {
                        val to = PlayerRules.chapterStep(ps.value.positionSec, video.chapters.map { it.start }, dir) ?: return
                        seek(to)
                        doc?.let { d -> d.wordAtTime(to).takeIf { it >= 0 }?.let { tview?.scrollToWord(it) } }
                    }
                    val chapterSteps = Modifier.swipeStep(
                        back = StepAction("Previous chapter") { stepChapter(-1) }.takeIf { activeChapter >= 0 },
                        next = StepAction("Next chapter") { stepChapter(1) }.takeIf { activeChapter < video.chapters.size - 1 },
                    )
                    if (video.chapters.isNotEmpty()) TextButton(onClick = { showChapters = true }, modifier = Modifier.weight(1f).then(chapterSteps)) {
                        Icon(Icons.Rounded.FormatListBulleted, "Chapters", Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            chapter?.title ?: "Chapters", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
                        )
                    } else Spacer(Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    // The loud button means one thing: you marked something that is not in Obsidian yet.
                    val clipped = video.clippedAt > 0
                    val unsaved = video.highlights.count { it.createdAt > video.clippedAt }
                    val label = when { !clipped -> "Clip"; unsaved > 0 -> "Clip $unsaved new"; else -> "Clipped" }
                    val icon = if (clipped && unsaved == 0) Icons.Rounded.Check else Icons.Rounded.Upload
                    // Once it is in Obsidian, hold the button to open its note there.
                    val openNote = Modifier.onHold("Open note in Obsidian", enabled = clipped) { openVideoNote(ctx, app, video) }
                    if (unsaved > 0) Button(onClick = { showSave = true }, modifier = openNote, shapes = ButtonDefaults.shapes()) {
                        Icon(icon, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(label, maxLines = 1)
                    } else FilledTonalButton(onClick = { showSave = true }, modifier = openNote, shapes = ButtonDefaults.shapes()) {
                        Icon(icon, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(label, maxLines = 1)
                    }
                }
            }
        }


        // The only control left in full screen. It is faint, so it does not pull the eye from the text.
        AnimatedVisibility(
            visible = immersive,
            modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.displayCutout).padding(top = 6.dp, end = 6.dp),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            // Text only has no play button or time, so the way back is a quiet text button beside this one.
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackToReadout(
                    backTo, style = MaterialTheme.typography.labelLarge, alignment = Alignment.CenterEnd,
                    padding = PaddingValues(horizontal = 8.dp),
                ) {}
                IconButton(onClick = { immersive = false }) {
                    Icon(Icons.Rounded.FullscreenExit, "Leave full screen", tint = scheme.onSurface.copy(alpha = 0.35f))
                }
            }
        }

        TextToolsSheets(textTools, video.meta.title, videoId, onOpenUrl = { openInBrowser(ctx, it) })
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 72.dp),
        ) { ObsiSnackbar(it) }
    } }

    // A highlight picked in search: show the place it came from.
    val pending by app.pendingSeek.collectAsState()
    LaunchedEffect(pending, videoId, doc, tview, status) {
        val p = pending ?: return@LaunchedEffect
        if (p.first != videoId) return@LaunchedEffect
        // Wait until it is known whether there is a transcript to scroll.
        if (status == Status.Loading) return@LaunchedEffect
        val d = doc
        val tv = tview
        if (transcript != null && (d == null || tv == null)) return@LaunchedEffect
        settleText()
        d?.wordAtTime(p.second)?.takeIf { it >= 0 }?.let { tv?.scrollToWord(it) }
        // The lesson was playing already, so loading it again did nothing: go to the place.
        val st = app.player.state.value
        if (st.videoId == videoId && !st.loading && kotlin.math.abs(st.positionSec - p.second) > 1.5) app.player.seekTo(p.second)
        app.pendingSeek.value = null
    }
    // Coming back to a video: the page opens where you are, not at the first line.
    var placed by remember(videoId) { mutableStateOf(false) }
    LaunchedEffect(videoId, doc, tview) {
        val d = doc ?: return@LaunchedEffect
        val tv = tview ?: return@LaunchedEffect
        if (placed) return@LaunchedEffect
        placed = true
        if (app.pendingSeek.value?.first == videoId) return@LaunchedEffect
        settleText()
        // Opened cold (the Continue shortcut, a widget, the notification): the player may not have this lesson yet,
        // and its position then is 0 or another lesson's. The place it was told to start at is where you are.
        val now = app.player.state.value
        val at = if (now.videoId == videoId && now.positionSec > 0) now.positionSec else (app.startOf(video).takeIf { !video.done } ?: video.resumeSec)
        d.wordAtTime(at).takeIf { it > 0 }?.let { tv.scrollToWord(it) }
    }

    if (showSave) {
        SaveSheet(
            video = video,
            lines = remember(transcript, settings.lineLength, video.chapters) {
                transcript?.let { Transcripts.toLines(it.cues, settings.lineLength, video.chapters) }.orEmpty()
            },
            onDismiss = { showSave = false },
            onDone = { message, ok ->
                showSave = false
                if (ok) app.library.edit(videoId) { it.copy(clippedAt = System.currentTimeMillis()) }
                scope.launch { snackbar.showSnackbar(message) }
            },
        )
    }
    if (showHighlights) {
        HighlightsSheet(
            video = video,
            onDismiss = { showHighlights = false },
            onJump = { h ->
                showHighlights = false
                seek(h.startSec)
                doc?.let { d -> d.wordAtTime(h.startSec).takeIf { it >= 0 }?.let { tview?.scrollToWord(it) } }
            },
        )
    }
    if (showChapters) {
        val sheet = rememberModalBottomSheetState()
        SmoothSheet(onDismissRequest = { showChapters = false }, sheetState = sheet) {
            // A long list gets a find box, like every picker in the Obsi apps. It opens at the chapter playing now.
            var find by remember { mutableStateOf("") }
            val shown = remember(video.chapters, find) {
                val all = video.chapters.withIndex().toList()
                if (find.isBlank()) all
                else all.mapNotNull { c -> Omni.fuzzy(c.value.title, find.trim())?.let { c to it.score } }.sortedByDescending { it.second }.map { it.first }
            }
            val list = androidx.compose.foundation.lazy.rememberLazyListState(
                initialFirstVisibleItemIndex = (LessonSteps.chapterToShow(activeChapter, video.chapters.size) - 2).coerceAtLeast(0),
            )
            Column(Modifier.padding(bottom = 24.dp)) {
                Text("Chapters", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
                if (video.chapters.size > 8) SearchField(find, { find = it }, "Find a chapter")
                if (find.isNotBlank() && shown.isEmpty()) Text(
                    "No chapter has that name.", Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.weight(1f, fill = false), state = list) {
                    items(shown, key = { it.index }) { (i, c) ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                showChapters = false
                                seek(c.start)
                                doc?.let { d -> d.wordAtTime(c.start).takeIf { it >= 0 }?.let { tview?.scrollToWord(it) } }
                            }.padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                Transcripts.formatTime(c.start),
                                Modifier.width(64.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (i == activeChapter) scheme.primary else scheme.onSurfaceVariant,
                            )
                            Text(
                                c.title, style = MaterialTheme.typography.bodyLarge,
                                color = if (i == activeChapter) scheme.primary else scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
    if (showActions) VideoActionsSheet(videoId, onDismiss = { showActions = false })
    if (showPlayback) PlaybackSheet(app.player, onDismiss = { showPlayback = false }, noun = "lesson")
    if (showAbout) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        SmoothSheet(onDismissRequest = { showAbout = false }, sheetState = sheet) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(video.meta.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    listOfNotNull(
                        video.meta.author.takeIf { it.isNotBlank() },
                        Template.formatDate(video.meta.published, "D MMM, YYYY"),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                )
                Text(video.meta.description.trim(), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

private fun Color.luminanceApprox(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue


// ---------- highlights sheet ----------

@Composable
internal fun HighlightsSheet(video: SavedVideo, onDismiss: () -> Unit, onJump: (Highlight) -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val snackbar = remember { SnackbarHostState() }
    var find by remember { mutableStateOf("") }
    // The note being written, if any. While one is open, a card's time button puts a link to that moment in it.
    var writing by remember { mutableStateOf<String?>(null) }
    val ps by app.player.state.collectAsState()
    val here = ps.videoId == video.meta.id
    // A file's place is a word, not a time: its button only jumps, and says "40% in".
    val isFile = video.meta.isFile
    val ordered = remember(video.highlights, find) { video.highlights.sortedBy { it.startSec }.filter { matchesQuery(find, it.text, it.note, it.tags.joinToString(" ")) } }
    // Read like a study sheet: in the order it is said, under the chapter it is in. A search shows only the matches.
    val rows = remember(ordered, video.chapters, find) {
        if (find.isBlank()) StudySheet.rows(ordered, video.chapters, all = true) else ordered.map { StudySheet.Row.Note(it) }
    }
    fun change(h: Highlight, block: (Highlight) -> Highlight) =
        app.library.edit(video.meta.id) { v -> v.copy(highlights = v.highlights.map { if (it.id == h.id) block(it) else it }) }
    SmoothSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Box {
            Column(Modifier.padding(bottom = 24.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (video.highlights.isEmpty()) "No highlights yet" else "Study sheet", style = MaterialTheme.typography.titleLarge)
                        if (video.highlights.isNotEmpty()) Text(
                            StudySheet.countWords(video.highlights), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // The whole sheet as Markdown, PDF, a web page or text, with the lesson's notes: the export kit.
                    if (video.highlights.isNotEmpty() && !isFile) IconButton(onClick = { LearnExport.lesson(video.meta.id) }) { Icon(Icons.Rounded.IosShare, "Save and share") }
                }
                if (video.highlights.isEmpty()) {
                    Text(
                        "Hold a word in the transcript. Drag the handles to take more, then pick a colour.",
                        Modifier.padding(horizontal = 24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // A long list is hard to scan. The box finds a word in what you highlighted or wrote.
                if (video.highlights.size >= 5) SearchField(find, { find = it }, "Search these highlights")
                if (find.isNotBlank() && ordered.isEmpty()) Text(
                    "No highlight matches \"$find\".", Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    itemsIndexed(rows, key = { _, r -> if (r is StudySheet.Row.Note) r.h.id else "ch" + (r as StudySheet.Row.Heading).start }) { _, row ->
                        if (row is StudySheet.Row.Heading) {
                            Text(
                                row.title, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 2.dp),
                                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                            )
                            return@itemsIndexed
                        }
                        val h = (row as StudySheet.Row.Note).h
                        val open = writing == h.id
                        var note by remember(h.id) { mutableStateOf(TextFieldValue(h.note, TextRange(h.note.length))) }
                        SaveWhenIdle(note.text, h.note) { n -> change(h) { it.copy(note = n) } }
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // The time: a jump to that moment, or, while its note is open, a link to it put in the note.
                                // Playing this lesson, the link is to the moment playing now.
                                val linkAt = if (here) ps.positionSec else h.startSec
                                val linking = open && !isFile
                                TextButton(onClick = {
                                    if (linking) {
                                        val (text, cursor) = NoteTime.insert(note.text, note.selection.min, note.selection.max, NoteTime.link(video.meta.id, linkAt))
                                        note = TextFieldValue(text, TextRange(cursor))
                                    } else onJump(h)
                                }) {
                                    if (linking) { Icon(Icons.Rounded.Link, "Put a link to this moment in the note", Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
                                    Text(if (linking) Transcripts.formatTime(linkAt) else placeLabel(video.meta, h.startSec))
                                }
                                Spacer(Modifier.weight(1f))
                                ColorDots(h.color) { i -> change(h) { it.copy(color = i) } }
                                IconButton(onClick = {
                                    app.library.edit(video.meta.id) { v -> v.copy(highlights = v.highlights.filterNot { it.id == h.id }) }
                                    scope.undoNotice(snackbar, "Highlight deleted") { app.library.edit(video.meta.id) { v -> v.copy(highlights = v.highlights + h) } }
                                }) { Icon(Icons.Rounded.Close, "Remove highlight") }
                            }
                            if (h.text.isNotBlank()) Text(h.text, style = MaterialTheme.typography.bodyLarge)
                            if (open) {
                                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                                OutlinedTextField(
                                    value = note,
                                    onValueChange = { note = it },
                                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                                    placeholder = { Text(if (isFile) "Add a note" else "Add a note. Tap the time to link to it") },
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    trailingIcon = { IconButton(onClick = { change(h) { it.copy(note = note.text) }; writing = null }) { Icon(Icons.Rounded.Check, "Done") } },
                                )
                            } else {
                                // Your note reads as text; a tap opens it to write.
                                Text(
                                    h.note.ifBlank { "Add a note" },
                                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Write a note") { writing = h.id }.padding(vertical = 4.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (h.note.isBlank()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (h.tags.isNotEmpty()) Text(
                                h.tags.joinToString(" ") { "#$it" }, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) { ObsiSnackbar(it) }
        }
    }
}

/** The text view lays its words out a frame or two after it gets them. Before that it has no line positions. */
private suspend fun settleText() = repeat(3) { androidx.compose.runtime.withFrameNanos { } }

/** Saves typed text shortly after typing stops, and once more when the box goes away. */
@Composable
private fun SaveWhenIdle(text: String, saved: String, onSave: (String) -> Unit) {
    LaunchedEffect(text) { if (text != saved) { delay(450); onSave(text) } }
    val latest by androidx.compose.runtime.rememberUpdatedState(text)
    val stored by androidx.compose.runtime.rememberUpdatedState(saved)
    val save by androidx.compose.runtime.rememberUpdatedState(onSave)
    DisposableEffect(Unit) { onDispose { if (latest != stored) save(latest) } }
}

/** Search box for the transcript in front of you. Shows how many matches and steps between them. */
@Composable
internal fun FindBar(query: String, count: Int, at: Int, onQuery: (String) -> Unit, onStep: (Int) -> Unit, onClose: () -> Unit, hint: String = "Find in this lesson") {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.weight(1f).focusRequester(focus),
            singleLine = true,
            placeholder = { Text(hint) },
            shape = RoundedCornerShape(50),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onStep(1) }),
        )
        Text(
            if (query.trim().length < 2) "" else if (count == 0) "None" else "${at + 1}/$count",
            Modifier.padding(horizontal = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IconButton(onClick = { onStep(-1) }, enabled = count > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Previous match") }
        IconButton(onClick = { onStep(1) }, enabled = count > 0) { Icon(Icons.Rounded.KeyboardArrowDown, "Next match") }
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close search") }
    }
}
