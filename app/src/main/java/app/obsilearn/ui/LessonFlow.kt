package app.obsilearn.ui

import app.obsi.core.ui.HighlightNoteBar
import app.obsi.core.data.ReadCounter
import app.obsi.core.data.readTimes
import app.obsi.core.data.readWhen
import app.obsi.core.data.ArticleDoc as ArticlePictures
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import app.obsi.core.R as CoreR
import app.obsi.core.data.ArticleDoc
import app.obsi.core.data.Highlights
import app.obsi.core.ui.customTypeface
import app.obsilearn.data.DocText
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.widthIn
import app.obsi.core.ui.ReaderStyle
import app.obsi.core.ui.TranscriptView
import app.obsi.core.ui.PictureSheet
import app.obsi.core.ui.rememberTextTools
import app.obsi.core.ui.VolumePageTurns
import app.obsi.core.ui.ReaderBrightness
import app.obsi.core.ui.TextToolsSheets
import app.obsi.core.ui.openInBrowser
import app.obsi.core.ui.listenSaveProgress
import app.obsi.core.ui.rememberPictures
import app.obsi.core.ui.rememberPageListen
import app.obsi.core.ui.PageListenPlayer
import app.obsi.core.ui.PageListen
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import app.obsi.core.ui.ReadingBar
import app.obsi.core.ui.ContentsSheet
import app.obsi.core.ui.ReadingSheet
import app.obsi.core.ui.headingsOf
import app.obsi.core.ui.timeLeftLabel
import app.obsi.core.ui.readerTypeface
import androidx.compose.material.icons.rounded.Headphones
import app.obsilearn.data.Lesson
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop

/** The icon for a file type, so a row of files can be told apart at a glance. */
fun fileIcon(ext: String): ImageVector = when (ext.lowercase()) {
    "pdf" -> Icons.Rounded.PictureAsPdf
    "ppt", "pptx", "key", "odp" -> Icons.Rounded.Slideshow
    "xls", "xlsx", "csv", "tsv", "ods", "numbers" -> Icons.Rounded.TableChart
    "zip" -> Icons.Rounded.FolderZip
    "png", "jpg", "jpeg", "gif", "webp", "heic" -> Icons.Rounded.Image
    "html", "htm" -> Icons.AutoMirrored.Rounded.Article
    else -> Icons.Rounded.Description
}

/**
 * The lesson's page and files, as a row of chips under the video. Each opens inside the app. A chip shows
 * a dot once the file has highlights.
 */
@Composable
fun LessonFilesRow(lessonId: String, lesson: Lesson?, modifier: Modifier = Modifier) {
    if (lesson == null || (lesson.page.isBlank() && lesson.resources.isEmpty())) return
    val app = LocalApp.current
    val ctx = LocalContext.current
    val videos by app.library.videos.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val files = buildList {
        if (lesson.page.isNotBlank()) add(Triple("Lesson page", lesson.page, "html"))
        lesson.resources.forEach { add(Triple(it.title, it.uri, it.ext)) }
    }
    LazyRow(modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(files, key = { it.second }) { (title, uri, ext) ->
            val marked = videos.firstOrNull { it.meta.id == app.fileId(lessonId, uri) }?.highlights?.isNotEmpty() == true
            Surface(
                onClick = { openFile(ctx, app, lessonId, uri, title, ext) },
                shape = RoundedCornerShape(14.dp), color = scheme.surfaceContainerHigh,
            ) {
                Row(Modifier.padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(fileIcon(ext), null, Modifier.size(18.dp), tint = scheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
                    if (marked) { Spacer(Modifier.width(6.dp)); Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.tertiary)) }
                }
            }
        }
    }
}

/**
 * The next lesson, as a card. [current] is the lesson you are in. Reading lessons and videos both open
 * from here, so a course flows on by itself. With [markDone], tapping it also marks this lesson done.
 */
@Composable
fun NextLessonCard(current: String, markDone: Boolean, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val next = remember(current) { app.nextLesson(current) }
    val scheme = MaterialTheme.colorScheme
    if (next == null) {
        val c = remember(current) { app.courses.find(current)?.first }
        // The end of the course: a way back to it, and once every lesson is done, a way to start again.
        val videos by app.library.videos.collectAsState()
        val allDone = c != null && c.lessons.isNotEmpty() && c.lessons.all { l -> videos.firstOrNull { it.meta.id == l.id }?.done == true }
        if (c != null) Surface(
            onClick = { nav.openCourseOf(current) },
            shape = RoundedCornerShape(20.dp), color = scheme.surfaceContainerHigh, modifier = modifier,
        ) {
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TaskAlt, null, tint = scheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (allDone) "You finished the course" else "No more lessons after this",
                        style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                    )
                    Text(c.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (allDone) androidx.compose.material3.TextButton(onClick = { app.startNewRound(c.id); nav.openCourseOf(current) }) { Text("Start again") }
                else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
            }
        }
        return
    }
    Surface(
        onClick = {
            if (markDone && app.library.get(current)?.done != true) { app.setDone(current, true); app.finished(current) }
            app.nextReading.value = null
            nav.openVideo(next.id)
        },
        shape = RoundedCornerShape(20.dp), color = scheme.primaryContainer, modifier = modifier,
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (next.media.isBlank()) Icons.AutoMirrored.Rounded.Article else Icons.Rounded.PlayArrow, null, tint = scheme.onPrimaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (next.media.isBlank()) "Next: reading" else "Next lesson",
                    style = MaterialTheme.typography.labelMedium, color = scheme.onPrimaryContainer.copy(alpha = 0.75f),
                )
                Text(next.title, style = MaterialTheme.typography.titleSmall, color = scheme.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onPrimaryContainer)
        }
    }
}

/**
 * What the top row of a file's page and its text share: find, the contents, reading settings and Listen.
 * The page holds it, so its menu can open what the text shows.
 */
class DocTools {
    var searching by mutableStateOf(false)
    var contents by mutableStateOf(false)
    var reading by mutableStateOf(false)
    var hasContents by mutableStateOf(false)
    var listen by mutableStateOf<PageListen?>(null)
    /** Listen was picked on the pages: start it once the text is up. */
    var listenSoon by mutableStateOf(false)
    /** The word at the top of the text, and the first word of the page in sight: so a switch keeps your place. Not state. */
    var textWord = -1
    var pageWord = -1

    /** What only the text has, let go when the pages show, so the menu does not offer it there. */
    fun leaveText() {
        hasContents = false; contents = false; searching = false; reading = false; listen = null
    }
}

/**
 * A file's text in the same reader as transcripts and articles: highlight with a finger, tap a highlight for
 * its note, tags and colour. The bar along the bottom is the same as ObsiRead's: highlights, the contents and
 * how much is left, Listen, reading settings, and Clip. Your place is kept by word, so the file opens where you stopped.
 */
@Composable
fun DocTextReader(itemId: String, built: ArticleDoc.Built, note: String, tools: DocTools, footer: @Composable () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val settings by app.settings.state.collectAsState()
    val videos by app.library.videos.collectAsState()
    val item = videos.firstOrNull { it.meta.id == itemId } ?: return
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val d = built.doc
    val colors = remember(d, item.highlights) { Highlights.colorByWord(d.words, item.highlights) }
    val noted = remember(d, item.highlights) { Highlights.notedRuns(d.words, item.highlights) }
    val runs = remember(d, item.highlights) { Highlights.runs(d.words, item.highlights) }
    val typeface = remember(settings.readerFont, settings.customFontPath, settings.fontWeight) { readerTypeface(ctx, settings) }
    val dark = scheme.background.let { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue } < 0.5f
    val style = ReaderStyle(
        textColor = scheme.onSurface.toArgb(),
        mutedColor = scheme.onSurfaceVariant.toArgb(),
        accent = scheme.primary.toArgb(),
        sizeSp = settings.readerFontSize,
        lineMult = settings.lineHeight,
        typeface = typeface,
        highlightAlpha = if (dark) 0.30f else 0.55f,
        holdSelects = settings.holdSelects,
        maxWidthPx = with(density) { (settings.maxWidth * settings.readerFontSize).dp.roundToPx() },
        highlighterOn = settings.highlighterEnabled,
        paragraphMult = settings.paragraphSpacing,
        letterEm = settings.letterSpacing,
        sidePx = with(density) { settings.sideMargin.dp.roundToPx() },
        justify = settings.justify,
        hyphenate = settings.hyphenate,
    )
    val screenW = ctx.resources.displayMetrics.widthPixels
    val imageWidth = minOf(style.maxWidthPx, screenW - with(density) { 36.dp.roundToPx() })
    val pictures = rememberPictures(built, imageWidth)
    val imageUrls = remember(built) { built.images.toMap() }
    // The picture under a held finger, by its place in the text. Its menu opens on it.
    var heldPicture by remember(itemId) { mutableStateOf<Int?>(null) }
    // Read aloud, the same as in ObsiRead: the voice reads the file, lights the word and keeps going with the screen off.
    val listen = rememberPageListen(itemId, item.meta.title, "", built)
    SideEffect { tools.listen = listen }
    LaunchedEffect(tools.listenSoon) {
        if (tools.listenSoon) { tools.listenSoon = false; if (!listen.hearing) listen.listenHere(); listen.showSheet = true }
    }
    val heads = remember(built) { headingsOf(built) }
    SideEffect { tools.hasContents = heads.size >= 2 }
    // Read only where it shows, never up here: it changes on every frame of a scroll, and reading it here
    // would lay the whole text out again each time.
    val progress = remember(itemId) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var showHighlights by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    // Find in this file. Searches only this text.
    var query by remember(itemId) { mutableStateOf("") }
    var matchCount by remember(itemId) { mutableIntStateOf(0) }
    var matchAt by remember(itemId) { mutableIntStateOf(-1) }
    // The text changed under the highlights (repeated page text hidden or shown): move each one back onto its words.
    LaunchedEffect(built) {
        val had = item.highlights
        val moved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            Highlights.reanchor(had, d.words.map { w -> d.text.substring(w.charStart, w.charEnd) })
        } ?: return@LaunchedEffect
        // One write. Highlights changed meanwhile are kept as they are.
        app.library.edit(itemId) { v -> if (v.highlights == had) v.copy(highlights = moved) else v }
    }

    var tview by remember { mutableStateOf<TranscriptView?>(null) }
    var editingId by remember(itemId) { mutableStateOf<String?>(null) }
    var atEnd by remember { mutableStateOf(false) }
    val word = remember(itemId) { androidx.compose.runtime.mutableIntStateOf(item.positionSec.toInt()) }
    val restored = remember(itemId) { booleanArrayOf(false) }
    val reads = remember(itemId) { ReadCounter(fromTop = item.positionSec <= 0.0) }
    androidx.activity.compose.BackHandler(enabled = editingId != null) { editingId = null }
    LaunchedEffect(editingId) { if (editingId == null) tview?.stopResize() }
    LaunchedEffect(tools.searching, tview) {
        tview?.searching = tools.searching
        if (!tools.searching) { tview?.clearSearch(); query = ""; matchCount = 0; matchAt = -1 }
    }
    androidx.activity.compose.BackHandler(enabled = tools.searching) { tools.searching = false }
    // The place is kept a moment after you stop scrolling, not on every pixel.
    LaunchedEffect(itemId) {
        androidx.compose.runtime.snapshotFlow { word.intValue }.drop(1).debounce(800).collect { w ->
            app.library.edit(itemId) { it.copy(positionSec = w.toDouble(), playedAt = System.currentTimeMillis()) }
        }
    }
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // A link to a place in this file while it is open already.
    val pending by app.pendingSeek.collectAsState()
    LaunchedEffect(pending, tview) {
        val p = pending ?: return@LaunchedEffect
        val tv = tview ?: return@LaunchedEffect
        if (p.first != itemId || !restored[0]) return@LaunchedEffect
        tv.post { tv.scrollToWord(p.second.toInt()) }
        app.pendingSeek.value = null
    }

    // A text short enough to fit on the screen never scrolls: look once it is laid out, so it still counts as read.
    LaunchedEffect(tview, built) {
        repeat(3) { kotlinx.coroutines.delay(400); tview?.let { it.onScrollDelta(0) } }
    }
    // A file reads like a book: Look up, Translate, page turns with the volume keys, brightness.
    val textTools = rememberTextTools()
    VolumePageTurns(settings.volumeKeysTurn && editingId == null) { tview?.page(it) }
    ReaderBrightness(settings.readerBrightness)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (tools.searching) FindBar(
                query = query, count = matchCount, at = matchAt, hint = "Find in this file",
                onQuery = {
                    query = it
                    matchCount = tview?.search(it) ?: 0
                    matchAt = if (matchCount > 0) 0 else -1
                },
                onStep = { step -> tview?.goToMatch(matchAt + step)?.let { matchAt = it } },
                onClose = { tools.searching = false },
            )
            if (note.isNotBlank()) Text(
                note, Modifier.fillMaxWidth().background(scheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { c -> TranscriptView(c).also { tview = it } },
                    update = { tv ->
                        tv.onSeek = { }
                        listen.attach(tv, d)
                        tv.onScrollDelta = {
                            val p = tv.progress()
                            progress.floatValue = p
                            atEnd = p > 0.97f
                            if (restored[0] && reads.at(p.toDouble())) app.fileRead(itemId)
                            tv.firstVisibleWord().let { w -> if (w >= 0 && restored[0]) { word.intValue = w; tools.textWord = w } }
                        }
                        tv.currentColor = settings.highlightColor
                        tv.onTapWord = { w ->
                            val h = Highlights.at(item.highlights, w)
                            when {
                                h != null -> { editingId = h.id; tv.startResize(h.id, h.w0..h.w1); true }
                                editingId != null -> { editingId = null; true }
                                else -> true
                            }
                        }
                        tv.tapEdges = settings.tapToTurn
                        textTools.attach(tv) { q -> tools.searching = true; query = q; matchCount = tv.search(q); matchAt = if (matchCount > 0) 0 else -1 }
                        tv.onPaint = { a, b, color ->
                            val next = Highlights.apply(item.highlights, d.words, d::plainText, a, b, color, settings.highlightStyle) { x, y -> if (settings.showPictures) ArticlePictures.picturesIn(built, x, y, tv.paintChars) else emptyList() }
                            app.library.edit(itemId) { it.copy(highlights = next) }
                            app.settings.update { s -> s.copy(highlightColor = color) }
                            val made = next.firstOrNull { it.w0 == minOf(a, b) && it.w1 == maxOf(a, b) }
                            editingId = made?.id
                            if (made != null) tv.post { tv.startResize(made.id, made.w0..made.w1) }
                        }
                        tv.onResize = { id, a, b -> app.library.edit(itemId) { it.copy(highlights = Highlights.resize(it.highlights, d.words, d::plainText, id, a, b)) } }
                        tv.onErase = { a, b -> app.library.edit(itemId) { it.copy(highlights = Highlights.erase(it.highlights, d.words, d::plainText, a, b)) } }
                        // A picture held down opens its own menu: highlight it, keep it, share it, copy it.
                        tv.onImageLongPress = { at, _ -> heldPicture = at; true }
                        tv.bind(d, style, built.styles, pictures, imageWidth, imageUrls)
                        tv.applyHighlights(colors, runs)
                        tv.applyNotes(noted)
                        if (!restored[0]) {
                            restored[0] = true
                            // A highlight's link or a search hit opens at its word; else where you stopped.
                            val asked = app.pendingSeek.value?.takeIf { it.first == itemId }?.second?.toInt()
                            if (asked != null) app.pendingSeek.value = null
                            val w = asked ?: item.positionSec.toInt()
                            if (w > 0) tv.post { tv.scrollToWord(w) }
                        }
                    },
                )
                // The end of the file: what comes next.
                androidx.compose.animation.AnimatedVisibility(
                    visible = atEnd && editingId == null,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                    enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
                ) { footer() }
                TextToolsSheets(textTools, item.meta.title, itemId, onOpenUrl = { openInBrowser(ctx, it) })
                androidx.compose.material3.SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                PageListenPlayer(listen, Modifier.align(Alignment.BottomCenter), showBar = editingId == null)
            }
            if (editingId == null) LiveProgress({ progress.floatValue }) { p -> ReadingBar(
                progress = p,
                timeLeft = timeLeftLabel(p, d.words.size),
                highlights = item.highlights.size,
                onHighlights = { showHighlights = true },
                hasContents = heads.size >= 2,
                onContents = { tools.contents = true },
                hearing = listen.hearing,
                canListen = true,
                onListen = { listen.listenHere() },
                onReading = null,
                clipped = item.clippedAt > 0,
                unsaved = item.highlights.count { it.createdAt > item.clippedAt },
                onClip = { showSave = true },
                listenSaving = listenSaveProgress(listen.readyDoc?.id),
            ) }
            FileHighlightBar(itemId, editingId, { editingId = null }, snackbar)
        }
    }

    val held = heldPicture
    val heldPic = held?.let { pictures[it] }
    if (held != null && heldPic != null) {
        val url = imageUrls[held]
        PictureSheet(
            bitmap = heldPic,
            url = url,
            title = item.meta.title,
            onSaid = { message -> scope.launch { snackbar.showSnackbar(message) } },
            onDismiss = { heldPicture = null },
            highlighted = url?.let { Highlights.ofPicture(item.highlights, it) } != null,
            onHighlight = url?.let { u -> {
                val had = Highlights.ofPicture(item.highlights, u)
                if (had != null) editingId = had.id
                else if (d.words.isNotEmpty()) {
                    // The picture's place is the first word after it.
                    val after = d.words.indexOfFirst { it.charStart > held }.let { if (it < 0) d.words.lastIndex else it }
                    val next = Highlights.addPicture(item.highlights, d.words, u, after, settings.highlightColor)
                    app.library.edit(itemId) { it.copy(highlights = next) }
                    editingId = Highlights.ofPicture(next, u)?.id
                }
            } },
        )
    }

    if (tools.contents) ContentsSheet(heads, heads.indexOfLast { it.word <= word.intValue }, onDismiss = { tools.contents = false }, findHint = "Find a heading") { h ->
        tools.contents = false
        tview?.scrollToWord(h.word)
    }
    if (tools.reading) ReadingSheet(onDismiss = { tools.reading = false }, behavior = false)
    if (showHighlights) HighlightsSheet(
        video = item,
        onDismiss = { showHighlights = false },
        onJump = { h -> showHighlights = false; if (h.w0 >= 0) tview?.scrollToWord(h.w0) },
    )
    if (showSave) SaveSheet(
        video = item,
        lines = emptyList(),
        onDismiss = { showSave = false },
        onDone = { message, ok ->
            showSave = false
            if (ok) app.library.edit(itemId) { it.copy(clippedAt = System.currentTimeMillis()) }
            scope.launch { snackbar.showSnackbar(message) }
        },
    )
}

/** Reads [value] in a scope of its own, so only [content] is laid out again when it changes. */
@Composable
private fun LiveProgress(value: () -> Float, content: @Composable (Float) -> Unit) = content(value())

/**
 * The note, tags and colour of the highlight being edited in a file, under the text or the pages.
 * Delete can be undone from [snackbar].
 */
@Composable
fun FileHighlightBar(itemId: String, editingId: String?, onClose: () -> Unit, snackbar: androidx.compose.material3.SnackbarHostState) {
    val app = LocalApp.current
    val settings by app.settings.state.collectAsState()
    val videos by app.library.videos.collectAsState()
    val item = videos.firstOrNull { it.meta.id == itemId } ?: return
    val scope = rememberCoroutineScope()
    val editing = item.highlights.firstOrNull { it.id == editingId }
    AnimatedVisibility(visible = editing != null) {
        var last by remember { mutableStateOf(editing) }
        if (editing != null) last = editing
        last?.let { h ->
            val vault = settings.linkedVault(settings.vault) ?: settings.vaultFolders.keys.firstOrNull()
            HighlightNoteBar(
                itemId = itemId,
                h = h,
                onNote = { text -> app.library.edit(itemId) { v -> v.copy(highlights = v.highlights.map { if (it.id == h.id) it.copy(note = text) else it }) } },
                tags = h.tags,
                onTags = { t -> app.library.edit(itemId) { v -> v.copy(highlights = v.highlights.map { if (it.id == h.id) it.copy(tags = t) else it }) } },
                vault = vault,
                suggestTags = remember(vault) { app.library.videos.value.flatMap { v -> v.highlights.flatMap { it.tags } }.distinct() },
                onTyping = { },
                onColor = { c ->
                    app.library.edit(itemId) { v -> v.copy(highlights = v.highlights.map { if (it.id == h.id) it.copy(color = c) else it }) }
                    app.settings.update { it.copy(highlightColor = c) }
                },
                onStyle = { st ->
                    app.library.edit(itemId) { v -> v.copy(highlights = v.highlights.map { if (it.id == h.id) it.copy(style = st) else it }) }
                    app.settings.update { it.copy(highlightStyle = st) }
                },
                onDelete = {
                    onClose()
                    app.library.edit(itemId) { v -> v.copy(highlights = v.highlights.filterNot { it.id == h.id }) }
                    scope.launch {
                        val r = snackbar.showSnackbar("Highlight deleted", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Short)
                        if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) app.library.edit(itemId) { v -> v.copy(highlights = v.highlights + h) }
                    }
                },
                onPlay = null,
                onClose = onClose,
                reviews = app.reviews,
            )
        }
    }
}

/**
 * What is inside a zip file. Tap a file to open it in the viewer; it is taken out of the zip first.
 * A long list has a box on top to find a file by a few letters of its name.
 */
@Composable
fun ZipList(zip: java.io.File, lessonId: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    // Read off the main thread: a big zip takes a while to list.
    val entries by androidx.compose.runtime.produceState<Result<List<DocText.Entry>>?>(null, zip) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { DocText.zipEntries(zip) } }
    }
    val got = entries ?: run { Loading("Opening the zip…"); return }
    val list = got.getOrNull()
    if (list == null) {
        Problem("This zip could not be opened", "It may be damaged, or locked with a password. Another app may open it.", retry = null)
        return
    }
    if (list.isEmpty()) {
        Problem("This zip is empty", "There are no files in it.", retry = null)
        return
    }
    var query by androidx.compose.runtime.saveable.rememberSaveable(zip.path) { mutableStateOf("") }
    val shown = remember(list, query) { zipFind(list, query) }
    var opening by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        if (list.size > 12) app.obsi.core.ui.SearchField(query, { query = it }, "Find a file")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Text(
                    if (query.isBlank()) "${list.size} files inside" else if (shown.isEmpty()) "No file matches" else "${shown.size} of ${list.size}",
                    Modifier.padding(start = 4.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
                )
            }
            items(shown, key = { it.path }) { e ->
                val name = e.path.substringAfterLast('/')
                val folder = e.path.substringBeforeLast('/', "")
                val ext = name.substringAfterLast('.', "").lowercase()
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainer)
                        .clickable(enabled = opening == null) {
                            opening = e.path
                            // Taken out of the zip off the main thread, then opened.
                            scope.launch {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { DocText.unzip(zip, e.path, java.io.File(ctx.cacheDir, "open/zip").also { it.mkdirs() }) }
                                }.onSuccess { f -> DocNav.requests.value = DocRequest(lessonId, android.net.Uri.fromFile(f).toString(), name.substringBeforeLast('.'), ext) }
                                    .onFailure { android.widget.Toast.makeText(ctx, "Could not take that file out of the zip.", android.widget.Toast.LENGTH_SHORT).show() }
                                opening = null
                            }
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(fileIcon(ext), null, tint = scheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val bits = listOfNotNull(folder.takeIf { it.isNotBlank() }, if (e.size > 0) sizeLabel(e.size) else null)
                        if (bits.isNotEmpty()) Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    if (opening == e.path) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else if (folder.isNotBlank()) Icon(Icons.Rounded.Folder, null, Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The files of a zip whose path has the letters of [query] in order, best first. All of them for a blank query. */
fun zipFind(list: List<DocText.Entry>, query: String): List<DocText.Entry> {
    val q = query.trim()
    if (q.isEmpty()) return list
    val words = q.split(' ').filter { it.isNotBlank() }
    return list.mapNotNull { e ->
        // The name counts more than the folders it is in.
        val name = e.path.substringAfterLast('/')
        var score = 0.0
        for (w in words) {
            val s = app.obsi.core.data.Omni.fuzzy(name, w)?.score?.plus(20) ?: app.obsi.core.data.Omni.fuzzy(e.path, w)?.score ?: return@mapNotNull null
            score += s
        }
        e to score
    }.sortedByDescending { it.second }.map { it.first }
}

fun sizeLabel(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes bytes"
}
