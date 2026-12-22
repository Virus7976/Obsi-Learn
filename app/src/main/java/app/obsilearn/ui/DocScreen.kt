package app.obsilearn.ui

import app.obsi.core.ui.JobsRing
import app.obsi.core.ui.StateRing
import app.obsi.core.ui.listenSaveProgress
import app.obsi.core.doc.PdfTextDoc
import app.obsi.core.data.ReadCounter
import app.obsi.core.data.readTimes
import app.obsi.core.data.readWhen
import app.obsi.core.ui.ColourGuideMenuItem
import app.obsi.core.ui.ContextMenuItem
import app.obsi.core.ui.PdfPageList
import app.obsi.core.ui.PdfPageMarks
import app.obsi.core.ui.rememberPdfFile
import app.obsi.core.ui.rememberPdfMarks
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import app.obsi.core.ui.ActionMenu
import app.obsi.core.ui.QuickAction
import app.obsi.core.ui.ReaderTheme
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Check
import app.obsi.core.ui.DrawerMenu
import app.obsi.core.ui.MenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.obsi.core.data.ArticleDoc
import app.obsi.core.ui.CountTime
import app.obsilearn.ObsiLearnApp
import app.obsi.core.doc.DocHtml
import app.obsilearn.data.DocText
import app.obsi.core.doc.PdfWords
import app.obsi.core.data.Highlights
import app.obsilearn.data.sampleSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import app.obsilearn.data.Lesson
import app.obsilearn.data.FileCache
import app.obsi.core.ui.MAX_QUICK
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import java.io.File

/** A file of a lesson to show inside the app. */
data class DocRequest(val lessonId: String, val uri: String, val title: String, val type: String = "")

/** The file viewer listens here, so any screen can open a lesson's file inside the app. */
object DocNav {
    val requests = MutableStateFlow<DocRequest?>(null)

    /** File types ObsiLearn shows itself. Every other type still opens here, with what can be read of it. */
    fun inApp(uri: String): Boolean = ext(uri).let { it == "pdf" || DocHtml.canShow(it) }

    fun ext(uri: String) = android.net.Uri.decode(uri).substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase()
}

/** The text of a file, ready for the reader, or why there is none. */
private class Read(val built: ArticleDoc.Built?, val note: String, val pages: Int)

/**
 * Shows a lesson's file inside the app. Most files show as text you can highlight, in the same reader as
 * transcripts. A PDF or a lesson page can also show as it really looks. A zip shows what is inside it.
 * A file nothing can read still says what it is, and offers another app.
 */
@Composable
fun DocScreen(req: DocRequest, onBack: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scheme = MaterialTheme.colorScheme
    val found = remember(req.lessonId) { app.courses.find(req.lessonId) }
    val lesson = found?.third
    val sourceId = found?.first?.sourceId.orEmpty()
    val ext = req.type.lowercase().ifBlank { DocNav.ext(req.uri) }
    val itemId = remember(req) { app.fileItem(req.lessonId, req.uri, req.title, ext) ?: app.fileId(req.lessonId, req.uri) }
    val videos by app.library.videos.collectAsState()
    val done = videos.firstOrNull { it.meta.id == req.lessonId }?.done == true
    val reading = lesson != null && lesson.media.isBlank()
    val next = remember(req.lessonId) { app.nextLesson(req.lessonId) }
    val toggleDone = { if (done) app.setDone(req.lessonId, false) else { app.setDone(req.lessonId, true); app.finished(req.lessonId) } }
    val goNext = { n: Lesson ->
        if (!done) { app.setDone(req.lessonId, true); app.finished(req.lessonId) }
        nav.openVideo(n.id)
    }

    var attempt by remember(req) { androidx.compose.runtime.mutableIntStateOf(0) }
    val file by produceState<Result<File>?>(null, req.uri, attempt) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { app.localFile(sourceId, req.uri) } }
    }
    // The text, built once off the main thread. Pictures in a lesson page are found next to it.
    val learn by app.learn.state.collectAsState()
    val cleanPdf = learn.cleanPdf
    val read by produceState<Read?>(null, file, cleanPdf) {
        val f = file?.getOrNull() ?: return@produceState
        value = withContext(Dispatchers.Default) {
            if (!DocText.maybe(ext)) return@withContext Read(null, "", 0)
            val pictures = File(ctx.cacheDir, "pdf-pictures")
            val out = runCatching {
                DocText.build(f, ext, pictures, cleanPdf) { src ->
                    runCatching { android.net.Uri.fromFile(app.localFile(sourceId, DocText.resolve(req.uri, src))).toString() }.getOrNull()
                }
            }.getOrNull()
            if (ext == "pdf") runCatching { FileCache.trimFolders(pictures) }
            val built = out?.let { runCatching { DocText.article(it.html, req.title) }.getOrNull() }?.takeIf { it.doc.words.isNotEmpty() }
            if (built != null) {
                // Kept for search, and so a highlight's place reads as "40% in".
                runCatching { app.textIndex.putFile(itemId, built.doc.words.map { w -> built.doc.text.substring(w.charStart, w.charEnd) }) }
                app.library.edit(itemId) { it.copy(meta = it.meta.copy(words = built.doc.words.size)) }
            }
            val pages = if (ext == "pdf") runCatching { ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } } }.getOrDefault(0) else 0
            Read(built, out?.note.orEmpty(), pages)
        }
    }

    // Text or the file's own look. A choice you made is kept for this file.
    val places by app.docPlaces.state.collectAsState()
    val hasOriginal = ext == "pdf" || ext in DocText.pages || (DocHtml.canShow(ext) && ext !in DocHtml.images)
    val r = read
    val saved = places[itemId]?.mode.orEmpty()
    // Listen picked on the pages shows the text, which reads aloud, for now only: your pick stays the pages.
    var textForListen by remember(itemId) { mutableStateOf(false) }
    val mode = if (textForListen) "text" else saved.takeIf { it.isNotBlank() } ?: when {
        r?.built == null -> "original"
        // A PDF of slides reads better as pages; a PDF of writing reads better as text.
        ext == "pdf" -> if (r.built.doc.words.size >= 120 * r.pages.coerceAtLeast(1)) "text" else "original"
        else -> "text"
    }
    val showText = mode == "text" && r?.built != null
    val f = file
    // A PDF that will show as pages shows them at once, while its text is still being read for highlights.
    val pagesNow = ext == "pdf" && f?.isSuccess == true && (if (r == null) saved == "original" || !PdfTextDoc.available else !showText)
    val webShown = r != null && f?.isSuccess == true && !showText && ext != "pdf" && ext != "zip" && ext !in DocHtml.images && hasOriginal
    val pdfFind = pagesNow && r?.built != null && PdfTextDoc.available
    // PDF pages follow the app's light or dark look until the sun or moon is tapped.
    val themeDark = scheme.background.let { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue } < 0.5f
    val darkPdf = if (learn.darkPdfSet) learn.darkPdf else themeDark
    // Opening a file is reading it now: it goes to the top of Reading now, in the pages too.
    LaunchedEffect(itemId) { app.library.edit(itemId) { it.copy(playedAt = System.currentTimeMillis()) } }
    // Reading a file counts as time spent, for the shared stats.
    CountTime(item = if (itemId in privateLessonIds(app)) "" else lesson?.title ?: req.title)

    // Find, the contents, Listen and reading settings: the top row and the text share them.
    val tools = remember(itemId) { DocTools() }
    // What only the text has goes when the pages show, so the menu does not offer it there.
    LaunchedEffect(showText) { if (!showText) tools.leaveText() }
    androidx.activity.compose.BackHandler(enabled = tools.searching && !showText) { tools.searching = false }
    var pageHighlights by remember(itemId) { mutableStateOf(false) }
    val settings by app.settings.state.collectAsState()
    // The reader colours you picked in reading settings, for the text. The pages keep the app's own.
    ReaderTheme(if (showText) settings.readerTheme else "app") {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(scheme.surface).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text(req.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(lesson?.title?.takeIf { it != req.title }, ext.uppercase().takeIf { it.isNotBlank() }).joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (hasOriginal && r?.built != null) {
                IconButton(onClick = {
                    // The place goes with you: the word at the top of the text, or the first word of the page.
                    if (showText) {
                        if (ext == "pdf") tools.textWord.takeIf { it >= 0 }?.let { app.pendingSeek.value = itemId to it.toDouble() }
                        textForListen = false
                        app.docPlaces.set(itemId) { it.copy(mode = "original") }
                    } else {
                        if (ext == "pdf") tools.pageWord.takeIf { it >= 0 }?.let { app.pendingSeek.value = itemId to it.toDouble() }
                        app.docPlaces.set(itemId) { it.copy(mode = "text") }
                    }
                }) {
                    if (showText) Icon(Icons.Rounded.AutoStories, if (ext == "pdf") "Show the pages" else "Show it as it looks")
                    else Icon(Icons.AutoMirrored.Rounded.Article, "Show as text you can highlight")
                }
            }
            if (ext == "pdf" && !showText) {
                IconButton(onClick = { app.learn.update { it.copy(darkPdf = !darkPdf, darkPdfSet = true) } }) {
                    Icon(if (darkPdf) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, if (darkPdf) "Show the PDF light" else "Show the PDF dark")
                }
            }
            val canFind = showText || pdfFind || webShown
            // The same top row as ObsiRead's reader: find, then the menu. The pages have the menu too.
            run {
                if (canFind) IconButton(onClick = { tools.searching = !tools.searching }) { Icon(Icons.Rounded.Search, "Find in this file") }
                var more by remember { mutableStateOf(false) }
                Box {
                    // A long job, like making context, shows as a ring round ⋮; the menu says what it is.
                    // Listen lives in this menu, so this file's audio saving for offline is a ring on ⋮ too,
                    // inside the jobs ring.
                    val listenSaving = listenSaveProgress(tools.listen?.readyDoc?.id)
                    JobsRing {
                        StateRing(visible = listenSaving != null, progress = listenSaving) {
                            IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                        }
                    }
                    DrawerMenu(expanded = more, onDismissRequest = { more = false }, shape = RoundedCornerShape(24.dp)) {
                        val listen = tools.listen
                        val quick = listOfNotNull(
                            QuickAction("find", "Find", Icons.Rounded.Search, on = tools.searching, enabled = canFind) { more = false; tools.searching = true },
                            QuickAction("contents", "Contents", Icons.AutoMirrored.Rounded.FormatListBulleted, enabled = tools.hasContents) { more = false; tools.contents = true },
                            QuickAction("listen", "Listen", Icons.Rounded.Headphones, on = listen?.hearing == true, enabled = listen != null || r?.built != null) {
                                more = false
                                if (listen != null) { if (!listen.hearing) listen.listenHere(); listen.showSheet = true }
                                // On the pages: show the text, which reads aloud, and start there.
                                else {
                                    if (ext == "pdf") tools.pageWord.takeIf { it >= 0 }?.let { app.pendingSeek.value = itemId to it.toDouble() }
                                    tools.listenSoon = true; textForListen = true
                                }
                            },
                            QuickAction("reading", "Text", Icons.Rounded.TextFields, on = tools.reading, enabled = showText, rowLabel = "Text and layout") { more = false; tools.reading = true },
                            if (reading) QuickAction("done", "Done", Icons.Rounded.TaskAlt, on = done) { more = false; toggleDone() } else null,
                            QuickAction("open", "Other app", Icons.AutoMirrored.Rounded.OpenInNew) { more = false; file?.getOrNull()?.let { openOutside(ctx, app, it) } },
                        )
                        val picked = settings.quickButtons ?: listOf("find", "contents", "listen", "reading")
                        // What is a button at the top is not a row as well.
                        val tiles = picked.filter { k -> quick.any { it.key == k } }.take(MAX_QUICK)
                        ActionMenu(
                            quick, picked,
                            onPicked = { keys -> app.settings.update { it.copy(quickButtons = keys) } },
                            always = listOf("reading"),
                            close = { more = false },
                        ) { _ ->
                            if (reading && "done" !in tiles) MenuItem(
                                text = { Text("Mark as done") },
                                leadingIcon = { Icon(Icons.Rounded.TaskAlt, null) },
                                trailingIcon = { if (done) Icon(Icons.Rounded.Check, "On", tint = scheme.primary) },
                                onClick = { more = false; toggleDone() },
                            )
                            if (reading && next != null) MenuItem(
                                text = { Text("Next: " + next.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null) },
                                onClick = { more = false; goNext(next) },
                            )
                            val docItem = videos.firstOrNull { it.meta.id == itemId }
                            if (pagesNow && docItem?.highlights?.isNotEmpty() == true) MenuItem(
                                text = { Text("Highlights") },
                                leadingIcon = { Icon(Icons.Rounded.BorderColor, null) },
                                trailingIcon = { Text("${docItem.highlights.size}", color = scheme.onSurfaceVariant) },
                                onClick = { more = false; pageHighlights = true },
                            )
                            ColourGuideMenuItem { more = false }
                            ContextMenuItem(itemId, docItem?.highlights?.any { it.text.isNotBlank() } == true) { more = false }
                            if (ext == "pdf") MenuItem(
                                text = {
                                    Column {
                                        Text("Hide repeated page text")
                                        Text(
                                            "Lines on every page, like a copyright note, and the page numbers. Not read aloud.",
                                            Modifier.width(220.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.CleaningServices, null) },
                                trailingIcon = { if (cleanPdf) Icon(Icons.Rounded.Check, "On", tint = scheme.primary) },
                                onClick = { more = false; app.learn.update { it.copy(cleanPdf = !it.cleanPdf) } },
                            )
                            if ("open" !in tiles) MenuItem(
                                text = { Text("Open in another app") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                                onClick = { more = false; file?.getOrNull()?.let { openOutside(ctx, app, it) } },
                            )
                        }
                    }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            when {
                f == null -> Loading("Getting the file…")
                f.isFailure -> Problem(
                    "Could not get the file",
                    app.explain(f.exceptionOrNull(), sourceId),
                    retry = { attempt++ },
                )
                pagesNow -> Column(Modifier.fillMaxSize()) {
                    // Say once how to highlight on the pages, when this PDF has text.
                    if (r?.built != null && PdfTextDoc.available) PagesHint()
                    PdfPages(f.getOrThrow(), itemId, r?.built, textComing = r == null, dark = darkPdf, tools = tools)
                }
                r == null -> Loading("Reading the file…")
                ext == "zip" -> ZipList(f.getOrThrow(), req.lessonId)
                ext in DocHtml.images -> ZoomImage(f.getOrThrow())
                showText -> DocTextReader(itemId, r.built!!, r.note, tools) { if (reading) NextLessonCard(req.lessonId, markDone = true, Modifier.fillMaxWidth()) }
                hasOriginal -> PageView(f.getOrThrow(), ext, itemId, tools) { src ->
                    runCatching { android.net.Uri.fromFile(app.localFile(sourceId, DocText.resolve(req.uri, src))).toString() }.getOrNull()
                }
                else -> {
                    val size = f.getOrNull()?.length()
                    Problem(
                        "ObsiLearn cannot read this file",
                        "It is a .$ext file" + (size?.let { ", " + sizeLabel(it) } ?: "") + "." +
                            (if (DocText.mayBeText(ext, size ?: 0L)) " No text could be found in it." else "") + " Another app on your phone may open it.",
                        retry = null,
                        action = "Open in another app" to { openOutside(ctx, app, f.getOrThrow()) },
                    )
                }
            }
        }
        // A reading lesson: say you are done, and go on. As text, that is in the menu and at the end of the text,
        // and the reading bar takes the bottom.
        if (reading && !showText) {
            Row(
                Modifier.fillMaxWidth().background(scheme.surfaceContainer).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = toggleDone) {
                    Icon(Icons.Rounded.TaskAlt, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (done) "Done" else "Mark as done")
                }
                if (next != null) {
                    Button(onClick = { goNext(next) }, modifier = Modifier.weight(1f)) {
                        Text("Next: " + next.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else if (!showText) Spacer(Modifier.navigationBarsPadding())
    }
    }
    // This file's highlights, from the pages' menu. A tap goes to its page.
    val docItem = videos.firstOrNull { it.meta.id == itemId }
    if (pageHighlights && docItem != null) HighlightsSheet(
        video = docItem,
        onDismiss = { pageHighlights = false },
        onJump = { h -> pageHighlights = false; if (h.w0 >= 0) app.pendingSeek.value = itemId to h.w0.toDouble() },
    )
}

private fun openOutside(ctx: android.content.Context, app: ObsiLearnApp, f: File) =
    app.openExternally(ctx, androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f))

@Composable
internal fun Loading(text: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        LinearProgressIndicator(Modifier.width(140.dp))
        Spacer(Modifier.height(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A problem, said plainly: what happened, what to do, and a button when there is one. */
@Composable
fun Problem(title: String, body: String, retry: (() -> Unit)?, action: Pair<String, () -> Unit>? = null) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (retry != null || action != null) Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (retry != null) Button(onClick = retry) { Text("Try again") }
            if (action != null) FilledTonalButton(onClick = action.second) { Text(action.first) }
        }
    }
}

/** One line over PDF pages: how to highlight on them. It can be closed for good. */
@Composable
private fun PagesHint() {
    val app = LocalApp.current
    val learn by app.learn.state.collectAsState()
    if (learn.pagesHintSeen) return
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BorderColor, null, Modifier.size(18.dp), tint = scheme.onSecondaryContainer)
            Spacer(Modifier.width(10.dp))
            Text("Hold a word, then drag, to highlight.", Modifier.weight(1f).padding(vertical = 10.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSecondaryContainer)
            IconButton(onClick = { app.learn.update { it.copy(pagesHintSeen = true) } }) { Icon(Icons.Rounded.Close, "Do not show this again", tint = scheme.onSecondaryContainer) }
        }
    }
}

/**
 * Every page of a PDF, one under the other, as wide as the screen. One finger scrolls; two fingers zoom
 * and move. Double tap zooms in and out. Drawn pages are kept, so scrolling back is instant. The page you
 * were on is kept for next time. A tap on the page number goes to any page. Find lights the words on the pages.
 *
 * [textComing]: the text is still being read; a link to a word waits for it.
 */
@Composable
private fun PdfPages(file: File, itemId: String, built: app.obsi.core.data.ArticleDoc.Built?, textComing: Boolean, dark: Boolean, tools: DocTools) {
    val app = LocalApp.current
    // Opened, and every page's size read, off the main thread: a long PDF has hundreds of pages to open.
    val opened = rememberPdfFile(file) ?: run { Loading("Reading the file…"); return }
    val pdf = opened.getOrNull()
    if (pdf == null) {
        Problem("This PDF could not be opened", "It may be damaged, or locked with a password. Another app may open it.", retry = null)
        return
    }
    val sizes = pdf.sizes
    val scheme = MaterialTheme.colorScheme
    val settings by app.settings.state.collectAsState()
    val videos by app.library.videos.collectAsState()
    val highlights = videos.firstOrNull { it.meta.id == itemId }?.highlights.orEmpty()
    var editingId by remember(itemId) { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(enabled = editingId != null) { editingId = null }
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Where each word is on its page, so the pages can be highlighted. The text reader works on Android 15
    // and up, and on 12 to 14 with a recent system update. It is null on older phones.
    val marks = rememberPdfMarks(file, built, pdf.lock)
    val words = marks?.words
    val start = remember(itemId) { app.docPlaces.of(itemId).page.coerceIn(0, (sizes.size - 1).coerceAtLeast(0)) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val total = built?.doc?.words?.size ?: app.library.get(itemId)?.meta?.words ?: 0
    // A highlight's link, or a search hit, opens at its page. Its place is a word, so the word is found on the pages.
    val pending by app.pendingSeek.collectAsState()
    LaunchedEffect(pending, words, textComing) {
        val p = pending ?: return@LaunchedEffect
        if (p.first != itemId || sizes.isEmpty()) return@LaunchedEffect
        // Where the words are takes a moment to work out. Wait a little for it, then go by how far in.
        // A new key (the words, or the text) starts this again, so the wait ends as soon as they are in.
        if (words == null && PdfTextDoc.available && (built != null || textComing)) kotlinx.coroutines.delay(if (textComing) 8000 else 3000)
        val w = p.second.toInt()
        val page = words?.pageOf(w) ?: PdfWords.pageByShare(w, total, sizes.size)
        state.scrollToItem(page.coerceIn(0, sizes.size - 1))
        app.pendingSeek.value = null
    }
    // The first word of the page in sight, so the text opens there when you switch.
    LaunchedEffect(words, total) {
        androidx.compose.runtime.snapshotFlow { state.firstVisibleItemIndex }.collect { p ->
            tools.pageWord = words?.firstWordOn(p) ?: if (total > 0) PdfWords.wordByShare(p, total, sizes.size) else -1
        }
    }
    val reads = remember(itemId) { ReadCounter(fromTop = start == 0) }
    LaunchedEffect(itemId) {
        // The last page counts as the end when you can see it, even with the page before it at the top.
        androidx.compose.runtime.snapshotFlow {
            val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (sizes.isEmpty()) 0.0 else if (last >= sizes.size - 1) 1.0 else state.firstVisibleItemIndex.toDouble() / sizes.size
        }.collect { f -> if (reads.at(f)) app.fileRead(itemId) }
    }
    LaunchedEffect(itemId) {
        androidx.compose.runtime.snapshotFlow { state.firstVisibleItemIndex }.drop(1).debounce(600).collect { p ->
            app.docPlaces.set(itemId) { it.copy(page = p) }
            // Reading pages counts as reading: the place in words moves with the page, never back.
            app.library.get(itemId)?.meta?.words?.takeIf { it > 0 && sizes.isNotEmpty() }?.let { w ->
                val at = w * (p + 1.0) / sizes.size
                if (at > (app.library.get(itemId)?.positionSec ?: 0.0)) app.library.edit(itemId) { it.copy(positionSec = at) }
            }
        }
    }

    // Find on the pages: every match on every page, read one page at a time.
    var query by remember(itemId) { mutableStateOf("") }
    var hits by remember(itemId) { mutableStateOf<List<PageHit>>(emptyList()) }
    var hitAt by remember(itemId) { androidx.compose.runtime.mutableIntStateOf(-1) }
    LaunchedEffect(tools.searching) { if (!tools.searching) { query = ""; hits = emptyList(); hitAt = -1 } }
    LaunchedEffect(query, marks) {
        val q = query.trim()
        val m = marks
        if (q.length < 2 || m == null) { hits = emptyList(); hitAt = -1; return@LaunchedEffect }
        kotlinx.coroutines.delay(300)
        val found = withContext(Dispatchers.IO) {
            (0 until m.text.pageCount).flatMap { i ->
                pdf.lock.withLock { runCatching { m.text.page(i) { p -> p.search(q).map { PageHit(i, it.second) } } }.getOrDefault(emptyList()) }
            }
        }
        hits = found
        // The first match from the page in sight on.
        hitAt = if (found.isEmpty()) -1 else found.indexOfFirst { it.page >= state.firstVisibleItemIndex }.let { if (it < 0) 0 else it }
        if (hitAt >= 0) state.scrollToItem(found[hitAt].page)
    }

    // A highlight made on a page: saved by the text view's word numbers, so it shows there too.
    fun commit(range: IntRange) {
        val b = built ?: return
        val doc = b.doc
        val now = app.library.get(itemId)?.highlights ?: return
        val next = Highlights.apply(now, doc.words, doc::plainText, range.first, range.last, settings.highlightColor) { x, y -> if (settings.showPictures) ArticleDoc.picturesIn(b, x, y) else emptyList() }
        app.library.edit(itemId) { it.copy(highlights = next) }
        editingId = next.firstOrNull { it.w0 == range.first && it.w1 == range.last }?.id
    }

    Column(Modifier.fillMaxSize()) {
        if (tools.searching) FindBar(
            query = query, count = hits.size, at = hitAt, hint = if (marks == null) "Getting the words ready…" else "Find in this file",
            onQuery = { query = it },
            onStep = { step ->
                if (hits.isNotEmpty()) {
                    hitAt = (hitAt + step).mod(hits.size)
                    val page = hits[hitAt].page
                    scope.launch { state.scrollToItem(page) }
                }
            },
            onClose = { tools.searching = false },
        )
        PdfPageList(
            pdf, state, dark, Modifier.weight(1f).background(if (dark) Color(0xFF0E0E0E) else scheme.surfaceContainerHighest),
            overlay = if (marks == null) null else { i, w, h, zoom ->
                PdfPageMarks(
                    marks, pdf.lock, i, w, h, highlights, settings.highlightColor, editingId,
                    onEdit = { editingId = it }, onPick = { commit(it) }, onDoubleTap = zoom,
                )
                if (hits.isNotEmpty()) FoundOnPage(hits, hitAt, i, w, scheme.primary)
            },
            canJump = true,
        ) {
            androidx.compose.material3.SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        FileHighlightBar(itemId, editingId, { editingId = null }, snackbar)
    }
}

/** One match of Find on the pages: its page, and its boxes there in page points. */
private class PageHit(val page: Int, val boxes: List<android.graphics.RectF>)

/** The matches on page [page], drawn over it; the one you are on stronger. [pageW] is the page's width in points. */
@Composable
private fun FoundOnPage(hits: List<PageHit>, at: Int, page: Int, pageW: Int, color: Color) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val k = size.width / pageW.coerceAtLeast(1)
        hits.forEachIndexed { n, hit ->
            if (hit.page != page) return@forEachIndexed
            hit.boxes.forEach { b ->
                drawRect(
                    color.copy(alpha = if (n == at) 0.45f else 0.2f),
                    topLeft = androidx.compose.ui.geometry.Offset(b.left * k, b.top * k),
                    size = androidx.compose.ui.geometry.Size((b.right - b.left) * k, (b.bottom - b.top) * k),
                )
            }
        }
    }
}

/** A picture, with pinch and double tap to zoom. */
@Composable
private fun ZoomImage(file: File) {
    // Read off the main thread, and no bigger than twice the screen: a camera photo is far bigger than that.
    val screen = LocalContext.current.resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) }
    val loaded by produceState<Result<Bitmap?>?>(null, file) {
        value = withContext(Dispatchers.IO) { runCatching { decodeScaled(file, screen * 2) } }
    }
    val r = loaded ?: run { Loading("Getting the picture…"); return }
    val bmp = r.getOrNull()
    if (bmp == null) { Problem("This picture could not be shown", "It may be damaged, or a type this phone cannot draw.", retry = null); return }
    var scale by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    off = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else off + pan
                }
            }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; off = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f }) },
        contentAlignment = Alignment.Center,
    ) {
        Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y })
    }
}


/** A picture, shrunk by whole halves until its longer side is at most [maxSide], so it fits in memory. */
private fun decodeScaled(file: File, maxSide: Int): Bitmap? {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.path, bounds)
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxSide) }
    return android.graphics.BitmapFactory.decodeFile(file.path, opts)
}

/**
 * A file as it really looks, in a web view: a lesson page with its pictures, or a document laid out.
 * In a dark theme the page is turned dark too, with its pictures kept as they are. How far down you were
 * is kept, and Find lights the words.
 */
@Composable
private fun PageView(file: File, ext: String, itemId: String, tools: DocTools, picture: (String) -> String?) {
    val app = LocalApp.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.let { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue } < 0.5f
    val html by produceState<String?>(null, file, dark) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (ext in DocText.pages) {
                    val doc = org.jsoup.Jsoup.parse(file.readText())
                    doc.select("img[src]").forEach { img ->
                        val src = img.attr("src")
                        if (!src.startsWith("data:") && !src.startsWith("http")) picture(src)?.let { img.attr("src", it) }
                    }
                    doc.select("script").remove()
                    if (dark) doc.head().append(
                        "<style>html{background:#141414;filter:invert(1) hue-rotate(180deg)} img,video,picture,svg{filter:invert(1) hue-rotate(180deg)}</style>",
                    )
                    doc.outerHtml()
                } else DocHtml.build(file, ext, dark)
            }.getOrElse { DocHtml.page("<p>Could not read this file: " + DocHtml.esc(it.message ?: "") + "</p>", dark) }
                ?: DocHtml.page("<p>This file type cannot be shown.</p>", dark)
        }
    }
    val h = html
    if (h == null) { Loading("Laying out the page…"); return }
    val web = remember { arrayOfNulls<android.webkit.WebView>(1) }
    // How far down, 0 to 1. Kept a moment after you stop scrolling.
    val down = remember(itemId) { mutableFloatStateOf(app.docPlaces.of(itemId).scroll) }
    LaunchedEffect(itemId) {
        androidx.compose.runtime.snapshotFlow { down.floatValue }.drop(1).debounce(600).collect { s -> app.docPlaces.set(itemId) { it.copy(scroll = s) } }
    }
    var query by remember(itemId) { mutableStateOf("") }
    var count by remember(itemId) { androidx.compose.runtime.mutableIntStateOf(0) }
    var at by remember(itemId) { androidx.compose.runtime.mutableIntStateOf(-1) }
    LaunchedEffect(tools.searching) { if (!tools.searching) { query = ""; count = 0; at = -1; web[0]?.clearMatches() } }
    Column(Modifier.fillMaxSize()) {
        if (tools.searching) FindBar(
            query = query, count = count, at = at, hint = "Find in this file",
            onQuery = { query = it; if (it.trim().length >= 2) web[0]?.findAllAsync(it.trim()) else { web[0]?.clearMatches(); count = 0; at = -1 } },
            onStep = { step -> web[0]?.findNext(step > 0) },
            onClose = { tools.searching = false },
        )
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { c ->
                android.webkit.WebView(c).apply {
                    web[0] = this
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    settings.allowFileAccess = true
                    @Suppress("DEPRECATION")
                    settings.allowFileAccessFromFileURLs = true
                    settings.javaScriptEnabled = false
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = ext in DocText.pages
                    setFindListener { active, matches, finished -> if (finished) { count = matches; at = if (matches > 0) active else -1 } }
                    setOnScrollChangeListener { v, _, y, _, _ ->
                        val w = v as android.webkit.WebView
                        @Suppress("DEPRECATION")
                        val range = w.contentHeight * w.scale - w.height
                        if (range > 0) down.floatValue = (y / range).coerceIn(0f, 1f)
                    }
                    webViewClient = object : android.webkit.WebViewClient() {
                        override fun shouldOverrideUrlLoading(v: android.webkit.WebView, r: android.webkit.WebResourceRequest): Boolean {
                            val u = r.url
                            if (u.scheme == "http" || u.scheme == "https") {
                                runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, u).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                return true
                            }
                            return false
                        }

                        // Back where you were. The page needs a moment to know its height.
                        override fun onPageFinished(v: android.webkit.WebView, url: String?) {
                            val s = down.floatValue
                            if (s <= 0f) return
                            v.postDelayed({
                                @Suppress("DEPRECATION")
                                val range = v.contentHeight * v.scale - v.height
                                if (range > 0) v.scrollTo(0, (s * range).toInt())
                            }, 200)
                        }
                    }
                }
            },
            update = { w ->
                if (w.tag == h) return@AndroidView
                w.tag = h
                w.loadDataWithBaseURL(android.net.Uri.fromFile(file.parentFile ?: file).toString() + "/", h, "text/html", "utf-8", null)
            },
            onRelease = { web[0] = null },
        )
    }
}
