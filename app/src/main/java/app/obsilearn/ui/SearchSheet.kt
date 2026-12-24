package app.obsilearn.ui

import app.obsi.core.lock.PrivateRules
import app.obsi.core.lock.PrivateMarks
import app.obsilearn.data.Named
import app.obsi.core.data.TextIndex.Item as IndexItem
import app.obsilearn.data.searchLessons
import app.obsi.core.ai.Meaning
import app.obsi.core.ui.findByMeaning
import app.obsi.core.export.AnalyzeSearch
import app.obsi.core.export.analyzeResult
import app.obsi.core.ui.knowledgeResults
import app.obsi.core.ui.knowledgeOffers
import app.obsi.core.ui.rememberOtherHits
import app.obsi.core.ui.rememberOthersDue
import app.obsi.core.data.Transcripts

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.School
import kotlinx.coroutines.isActive
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.obsilearn.data.Hit
import app.obsilearn.data.contentKey
import app.obsi.core.data.HighlightColors
import app.obsilearn.data.HitKind
import app.obsilearn.data.LibrarySearch
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import app.obsi.core.search.SearchHints
import app.obsi.core.search.SearchHistory
import app.obsi.core.search.SearchOpen
import app.obsi.core.search.Words
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.PlayCircle

/**
 * One search box for everything you saved, like Obsidian's Omnisearch. It finds videos, the words you
 * highlighted, your timed notes, playlists and channels. Type `#` to look only at tags.
 * A highlight opens the reader at the place it came from.
 *
 * Filters stay hidden until a colon is typed (`by:`, `tag:`, `is:new`, `in:files`, `after:7d`, `>20m`, see
 * [LibrarySearch]); then a row of hints unfolds under the box. The keyboard's search key opens the top result.
 * With the box empty: your last searches and what you opened from search lately, each one a hold or a swipe
 * from gone (with Undo). A search you only read the results of is kept too, when the sheet closes. Undo for a
 * hold menu's one-tap changes shows on the sheet's own notice line. [startWith] opens it with words already in,
 * like the last search (hold the search button).
 */
@Composable
fun LibrarySearchSheet(onDismiss: () -> Unit, onOpenPlaylist: (String) -> Unit, startWith: String = "") {
    val app = LocalApp.current
    val nav = LocalNav.current
    val settings by app.settings.state.collectAsState()
    // Private courses and their lessons are never found here: Settings › Private has them.
    val videos = app.library.videos.collectAsState().value.shownLessons()
    val playlists by app.playlists.all.collectAsState()
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf(startWith) }
    var filter by remember { mutableStateOf<HitKind?>(null) }
    val savedOpens by SearchHistory.opens.collectAsState()
    val opens = savedOpens ?: SearchHistory.load(androidx.compose.ui.platform.LocalContext.current)
    val undo = rememberSearchUndo()
    // Notices with Undo show on the sheet itself: Home's line is hidden under it.
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // What the filters can be, from your own courses: the teachers, courses and tags you have most of come first.
    val hintKeys = remember(videos) {
        SearchHints.standard(
            byLabel = "Teacher or course",
            byValues = SearchHints.byCount(videos.flatMap { listOf(it.meta.course.ifBlank { it.meta.author }) }),
            tags = SearchHints.byCount(videos.flatMap { it.tags + it.category }),
            inValues = listOf("lessons", "files", "courses", "highlights", "text", "playlists"),
        )
    }
    val sq = remember(query) { LibrarySearch.query(query) }
    /** The words without the filters, for the searches that know no filters (full text, meaning, other apps). */
    val words = sq.text.trim()
    val focus = remember { FocusRequester() }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    LaunchedEffect(Unit) { sheet.awaitOpen(); runCatching { focus.requestFocus() } }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val courseData by app.courses.state.collectAsState()
    // Courses, and every file of every course by its name, even one never opened.
    // Private courses, and those in a private folder, are found only while Settings › Private is open.
    val hiddenMarks by PrivateMarks.inLists.collectAsState()
    val named = remember(courseData, hiddenMarks) {
        val cs = PrivateRules.shown(app.courses.courses, hiddenMarks, "course") { it.id }.filterNot { app.inPrivateFolder(it, hiddenMarks) }
        cs.map { c -> Named(c.id, c.title, if (isPodcast(app, c)) "Podcast" else "${c.lessons.size} lessons") } to
            courseFiles(cs).map { f -> Named(f.lessonId, f.title, f.course.title + if (f.title != f.lessonTitle) " · " + f.lessonTitle else "", f.uri, f.ext) }
    }
    // Not keyed on the list itself: the place of what plays changes it every few seconds.
    val videoKey = remember(videos) { videos.contentKey() }
    // The words of every transcript and file are read once, while you start to type, so the first search is quick.
    LaunchedEffect(Unit) {
        val job = coroutineContext
        withContext(Dispatchers.IO) { app.textIndex.warm(videos.map { IndexItem(it.meta.id, it.meta.isFile) }) { job.isActive } }
    }
    val all by produceState(emptyList<Hit>(), query, videoKey, playlists, named) {
        // Wait for a pause in the typing; a newer letter stops a search no one wants any more.
        delay(150)
        val job = coroutineContext
        value = withContext(Dispatchers.IO) {
            val titled = videos.associateBy { it.meta.id }
            // Inside transcripts and files: the phrase as you typed it, in what the filters leave.
            val inText = words.isNotBlank() && !words.startsWith("#") && sq.inOk("text")
            val inside = if (!inText) emptyList<Hit>() else runCatching { app.textIndex.searchLessons(words, LibrarySearch.pool(query, videos), alive = { job.isActive }) }.getOrDefault(emptyList()).mapNotNull { f ->
                val v = titled[f.id] ?: return@mapNotNull null
                Hit(
                    HitKind.Text, v.meta.title, app.placeOf(f.id, f.at), snippet = f.snippet,
                    snippetMatch = f.matchStart until (f.matchStart + f.matchLen), score = 30.0, videoId = f.id, sec = f.at,
                )
            }
            // A file already opened is a lesson-like item in the list above, so it is not shown twice.
            val files = named.second.filter { app.fileId(it.id, it.ref) !in titled }
            (LibrarySearch.search(query, videos, playlists, place = { v, s -> app.placeOf(v.meta.id, s) }) +
                LibrarySearch.named(query, named.first, HitKind.Course) +
                LibrarySearch.named(query, files, HitKind.File)).sortedByDescending { it.score } + inside
        }
    }
    // The other Obsi apps answer too, so one search finds everything.
    val others = rememberOtherHits(if (sq.hasFilters) "" else words)
    val counts = all.groupingBy { it.kind }.eachCount()
    val shown = if (filter == null || counts[filter] == null) all else all.filter { it.kind == filter }
    // The words typed when the sheet closes, while they found something: kept as a recent search.
    val closing = remember { arrayOf("") }
    closing[0] = if (shown.isNotEmpty() || others.isNotEmpty()) query else ""
    DisposableEffect(Unit) {
        onDispose { closing[0].takeIf { it.isNotBlank() }?.let { q -> app.settings.update { it.copy(recentSearches = SearchHistory.keepOnClose(it.recentSearches, q, found = true)) } } }
    }

    // A hold on a lesson's row: the same menu as on Home, out of the row. A deeper choice opens its sheet.
    var holdKey by remember { mutableStateOf<String?>(null) }
    var holdOpen by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<String?>(null) }
    var actionsStep by remember { mutableStateOf<String?>(null) }

    fun open(h: Hit) {
        if (query.isNotBlank()) app.settings.update { it.copy(recentSearches = SearchHistory.addSearch(it.recentSearches, query)) }
        // A file keeps its type and address with it, so it opens again from the empty box.
        SearchHistory.opened(ctx, SearchOpen(
            h.kind.name, h.videoId.ifEmpty { h.ref }, h.title,
            h.snippet?.takeIf { h.kind == HitKind.Highlight || h.kind == HitKind.Text }?.let { Words.clip(it.removePrefix("…"), 80) } ?: h.subtitle,
            h.sec, if (h.kind == HitKind.File) h.ext + "|" + h.ref else "",
        ))
        when (h.kind) {
            HitKind.Video -> nav.openVideo(h.videoId)
            HitKind.Highlight, HitKind.Text -> {
                // Start the reader at the highlight. A video that is already playing is moved there now.
                app.library.edit(h.videoId) { it.copy(positionSec = h.sec) }
                if (app.player.state.value.videoId == h.videoId) app.player.seekTo(h.sec)
                app.pendingSeek.value = h.videoId to h.sec
                nav.openVideo(h.videoId)
            }
            HitKind.Playlist -> onOpenPlaylist(h.ref)
            HitKind.Course -> nav.openCourse(h.videoId)
            HitKind.File -> openFile(ctx, app, h.videoId, h.ref, h.title, h.ext)
        }
        onDismiss()
    }

    SmoothSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
            // The same round box as the other Obsi apps, so filters colour in it the same way.
            SearchField(
                query, { query = it; filter = null }, "Search courses, lessons, highlights, notes and files", Modifier.focusRequester(focus),
                filterKeys = LibrarySearch.KEYS,
                onGo = { shown.firstOrNull()?.let { open(it) } },
            )
            SearchHintRow(query, hintKeys, { query = it; filter = null })

            if (query.isNotBlank() && counts.size > 1) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All · ${all.size}") }) }
                    items(HitKind.entries.filter { counts[it] != null }, key = { it.name }) { k ->
                        FilterChip(
                            selected = filter == k, onClick = { filter = if (filter == k) null else k },
                            label = { Text(kindLabel(k) + " · " + counts[k]) },
                        )
                    }
                }
            }

            if (query.isBlank()) {
                EmptyState(
                    recent = settings.recentSearches,
                    onRecent = { query = it },
                    onFill = { query = "$it " },
                    onForget = { r ->
                        val before = app.settings.state.value.recentSearches
                        app.settings.update { s -> s.copy(recentSearches = s.recentSearches.filter { it != r }) }
                        val back: () -> Unit = { app.settings.update { s -> s.copy(recentSearches = before) } }
                        back
                    },
                    onClearRecent = {
                        val before = app.settings.state.value.recentSearches
                        app.settings.update { s -> s.copy(recentSearches = emptyList()) }
                        val back: () -> Unit = { app.settings.update { s -> s.copy(recentSearches = before) } }
                        back
                    },
                    // A lesson that is gone, or now private, is not offered. Courses and files are checked when opened.
                    opens = opens.filter { o -> o.kind !in setOf(HitKind.Video.name, HitKind.Highlight.name, HitKind.Text.name) || videos.any { it.meta.id == o.ref } },
                    onOpenRecent = { o ->
                        HitKind.entries.firstOrNull { it.name == o.kind }?.let { k ->
                            val ext = if (k == HitKind.File) o.id.substringBefore('|') else ""
                            val ref = if (k == HitKind.File) o.id.substringAfter('|') else if (k == HitKind.Playlist) o.ref else ""
                            open(Hit(k, o.title, o.subtitle, videoId = if (k == HitKind.Playlist) "" else o.ref, sec = o.sec, ref = ref, ext = ext))
                        }
                    },
                    onForgetOpen = { o ->
                        val at = opens.indexOfFirst { it.key == o.key }
                        SearchHistory.forget(ctx, o)
                        val back: () -> Unit = { SearchHistory.restore(ctx, o, at) }
                        back
                    },
                    undo = undo,
                    videosWithHighlights = videos,
                    onOpen = ::open,
                )
            } else if (shown.isEmpty() && others.isEmpty() && (sq.hasFilters || (!AnalyzeSearch.matches(words) && !knowledgeOffers(ctx, words))) && (sq.hasFilters || !Meaning.offered(words))) {
                Text(
                    when {
                        sq.badDates.isNotEmpty() -> "\"${sq.badDates.first().value}\" is not a date this can read. Try 2024-03, 7d or month."
                        sq.hasFilters -> "Nothing matches \"${query.trim()}\". Take a filter off, or try fewer letters."
                        else -> "Nothing matches \"${query.trim()}\". Try fewer letters, or a word from the note."
                    },
                    Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                    // One quiet row finds your highlights by meaning, not only by their words. Not for a filtered search.
                    // "analyze", "deep" or "AI": your analyses, or how to set AI up.
                    if (!sq.hasFilters) analyzeResult(words)
                    // Ask, Everything about X, what AI did and what it found in your items.
                    if (!sq.hasFilters) knowledgeResults(words)
                    if (!sq.hasFilters) findByMeaning(words)
                    // Keys must never repeat, or the list crashes: the same word twice in one line is two hits.
                    items(shown.distinctBy { hitKey(it) }, key = { hitKey(it) }) { h ->
                        val lesson = (h.kind == HitKind.Video || h.kind == HitKind.Highlight || h.kind == HitKind.Text)
                        val id = h.videoId.takeIf { lesson && it.isNotEmpty() && videos.any { v -> v.meta.id == it } }
                        Box {
                            HitRow(h, onLongClick = id?.let { { holdKey = hitKey(h); holdOpen = true } }) { open(h) }
                            if (id != null && holdKey == hitKey(h)) VideoHoldMenu(
                                id, holdOpen, onDismiss = { holdOpen = false }, onOpen = { nav.openVideo(it); onDismiss() },
                                onSheet = { step -> actionsStep = step; actionsFor = id },
                                onToggleDone = { x ->
                                    videos.firstOrNull { it.meta.id == x }?.let { v ->
                                        val was = v.done
                                        app.setDone(x, !was)
                                        scope.undoNotice(snackbar, if (was) "Marked as not done" else "Marked as done") { app.setDone(x, was) }
                                    }
                                },
                                notice = { said, back -> scope.undoNotice(snackbar, said, back) },
                            )
                        }
                    }
                    otherAppsResults(others, words)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(bottom = 8.dp)) { ObsiSnackbar(it) }
        }
    }
    actionsFor?.let { id -> VideoActionsSheet(id, startStep = actionsStep, onDismiss = { actionsFor = null; actionsStep = null }) }
}

private fun hitKey(h: Hit) = listOf(h.kind.name, h.videoId, h.sec.toString(), h.ref, h.snippetMatch?.first?.toString().orEmpty(), h.title).joinToString("|")

private fun kindLabel(k: HitKind) = when (k) {
    HitKind.Video -> "Videos"
    HitKind.Highlight -> "Highlights"
    HitKind.Text -> "Inside"
    HitKind.Playlist -> "Playlists"
    HitKind.Course -> "Courses"
    HitKind.File -> "Files"
}

@Composable
private fun EmptyState(
    recent: List<String>,
    onRecent: (String) -> Unit,
    onFill: (String) -> Unit,
    onForget: (String) -> (() -> Unit),
    onClearRecent: () -> (() -> Unit),
    opens: List<SearchOpen>,
    onOpenRecent: (SearchOpen) -> Unit,
    onForgetOpen: (SearchOpen) -> (() -> Unit),
    undo: SearchUndo,
    videosWithHighlights: List<app.obsilearn.data.SavedVideo>,
    onOpen: (Hit) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val app = LocalApp.current
    // The newest highlights, so the box is useful before you type anything.
    val latest = remember(videosWithHighlights) {
        videosWithHighlights.flatMap { v -> v.highlights.filter { it.text.isNotBlank() || it.note.isNotBlank() }.map { h -> v to h } }
            .sortedByDescending { (v, h) -> maxOf(h.createdAt, v.addedAt) }
            .take(6)
            .map { (v, h) ->
                Hit(
                    HitKind.Highlight, v.meta.title, app.placeOf(v.meta.id, h.startSec),
                    snippet = h.text.ifBlank { h.note }.take(140), videoId = v.meta.id, sec = h.startSec, color = h.color,
                )
            }
    }
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        recentSearches(recent, undo, onSearch = onRecent, onFill = onFill, onForget = onForget, onClear = onClearRecent)
        recentOpens(
            opens, undo, onOpen = onOpenRecent, onForget = onForgetOpen,
            icon = { o ->
                when (o.kind) {
                    HitKind.Highlight.name -> Icons.Rounded.FormatQuote
                    HitKind.Text.name -> Icons.Rounded.Subtitles
                    HitKind.Playlist.name -> Icons.Rounded.QueueMusic
                    HitKind.Course.name -> Icons.Rounded.School
                    HitKind.File.name -> Icons.Rounded.Description
                    else -> Icons.Rounded.PlayCircle
                }
            },
        )
        if (latest.isNotEmpty()) {
            item("lh") {
                Text(
                    "Latest highlights", Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
                )
            }
            items(latest.distinctBy { hitKey(it) }, key = { "l" + hitKey(it) }) { h -> HitRow(h) { onOpen(h) } }
        } else if (recent.isEmpty() && opens.isEmpty()) {
            item("none") {
                Text(
                    "Type a few letters of a title, a course, or a phrase you highlighted. Use # to look only at tags, or a colon for filters like by: and in:files.",
                    Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HitRow(h: Hit, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = if (onLongClick != null) "Actions" else null, onLongClick = onLongClick, onClick = onClick).padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        when (h.kind) {
            HitKind.Video -> LessonArt(h.videoId, Modifier.size(width = 64.dp, height = 38.dp).clip(RoundedCornerShape(10.dp)))
            HitKind.Text -> Box(Modifier.size(width = 64.dp, height = 38.dp).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                val ext = LocalApp.current.library.get(h.videoId)?.meta?.ext.orEmpty()
                Icon(if (ext.isBlank()) Icons.Rounded.Subtitles else fileIcon(ext), null, tint = scheme.primary, modifier = Modifier.size(20.dp))
            }
            HitKind.Highlight -> {
                val c = HighlightColors.getOrNull(h.color)?.ui?.let { Color(it) } ?: scheme.primary
                // The colour you marked it in, the same bar as on the highlights page.
                Box(Modifier.padding(top = 3.dp).size(width = 4.dp, height = 34.dp).clip(RoundedCornerShape(2.dp)).background(c))
            }
            HitKind.Course -> Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.School, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
            }
            HitKind.File -> Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                Icon(fileIcon(h.ext), null, tint = scheme.primary, modifier = Modifier.size(20.dp))
            }
            HitKind.Playlist -> Box(Modifier.size(38.dp).clip(CircleShape).background(scheme.tertiaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.QueueMusic, null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (h.kind == HitKind.Highlight || h.kind == HitKind.Text) {
                // The words come first, because they are what you were looking for.
                h.snippet?.let { s ->
                    Text(
                        buildAnnotatedString {
                            append(s)
                            h.snippetMatch?.let { r -> addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = scheme.primary), r.first, (r.last + 1).coerceAtMost(s.length)) }
                        },
                        style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    h.title + if (h.subtitle.isNotBlank()) " · " + h.subtitle else "",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            } else {
                Text(marked(h.title, h.matched, scheme.primary), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (h.subtitle.isNotBlank()) Text(
                    h.subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
