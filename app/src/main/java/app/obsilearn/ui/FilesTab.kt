package app.obsilearn.ui

import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import app.obsi.core.data.ReadCounter
import app.obsi.core.data.readTimes
import app.obsi.core.data.readWhen
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.obsilearn.data.Course
import app.obsilearn.data.SavedVideo

/** One file of a lesson, as the Files tab lists it. */
class CourseFile(val course: Course, val lessonId: String, val lessonTitle: String, val title: String, val uri: String, val ext: String)

/** The kinds the Files tab can show alone. */
val FileKinds = listOf("all" to "All", "pdf" to "PDFs", "doc" to "Documents", "slides" to "Slides", "sheet" to "Sheets", "page" to "Pages", "other" to "Other")

fun kindOf(ext: String): String = when (ext.lowercase()) {
    "pdf" -> "pdf"
    "doc", "docx", "odt", "rtf", "txt", "md", "epub", "pages" -> "doc"
    "ppt", "pptx", "key", "odp" -> "slides"
    "xls", "xlsx", "csv", "tsv", "ods", "numbers" -> "sheet"
    "html", "htm" -> "page"
    else -> "other"
}

/** Every file in every course, in course order. A module's loose files come after its lessons' files. */
fun courseFiles(courses: List<Course>): List<CourseFile> = courses.flatMap { c ->
    c.modules.flatMap { m ->
        m.lessons.flatMap { l ->
            (if (l.page.isNotBlank()) listOf(CourseFile(c, l.id, l.title, if (l.media.isBlank()) l.title else "Lesson page", l.page, "html")) else emptyList()) +
                l.resources.map { r -> CourseFile(c, l.id, l.title, r.title, r.uri, r.ext) }
        } + (c.ownerOf(m)?.let { owner -> m.resources.map { r -> CourseFile(c, owner, m.title, r.title, r.uri, r.ext) } } ?: emptyList())
    }
}

/**
 * The Files tab: every PDF, worksheet, deck and page of your courses in one place, grouped by course.
 * Each row says how far you read and how many highlights it has. Tap to read it in the app.
 */
fun LazyListScope.filesTab(
    files: List<CourseFile>,
    items: Map<String, SavedVideo>,
    fileId: (String, String) -> String,
    /** Whether one file is kept on the phone: by the file, not by its lesson. */
    offline: (CourseFile) -> Boolean,
    kind: String,
    onKind: (String) -> Unit,
    onOpen: (CourseFile) -> Unit,
    onMore: (CourseFile) -> Unit = {},
    /** "course": grouped in course order. "recent": what you read last first. "name": by name. */
    sort: String = "course",
    onSort: (String) -> Unit = {},
) {
    val present = files.map { kindOf(it.ext) }.toSet()
    val shown = if (kind == "all") files else files.filter { kindOf(it.ext) == kind }
    if (files.isEmpty()) {
        item("files-empty") {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No files yet", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "PDFs, worksheets, slides and pages from your courses show up here, all in one place.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    item("files-kinds") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
            LazyRow(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (present.size > 1) items(FileKinds.filter { it.first == "all" || it.first in present }, key = { it.first }) { (id, label) ->
                    FilterChip(selected = kind == id, onClick = { onKind(id) }, label = { Text(label) })
                }
            }
            SortMenu(sort, onSort)
        }
    }
    if (sort != "course") {
        fun last(f: CourseFile) = items[fileId(f.lessonId, f.uri)]?.let { maxOf(it.playedAt, it.updatedAt) } ?: 0L
        val list = if (sort == "recent") shown.sortedByDescending(::last)
        else shown.sortedWith(compareBy(app.obsilearn.data.Layout.natural) { it.title })
        items(list, key = { "files-s-" + it.lessonId + it.uri }) { f -> FileRow(f, items[fileId(f.lessonId, f.uri)], offline(f), onMore = { onMore(f) }) { onOpen(f) } }
        return
    }
    // What you read last comes first, so you can go back to it in one tap.
    val now = if (kind == "all") shown.mapNotNull { f -> items[fileId(f.lessonId, f.uri)]?.let { f to it } }
        .filter { (_, v) -> v.playedAt > 0 || v.positionSec > 0 }
        .sortedByDescending { (_, v) -> maxOf(v.playedAt, v.updatedAt) }.take(3) else emptyList()
    if (now.isNotEmpty()) {
        item("files-now-h") {
            Text("Reading now", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp))
        }
        items(now, key = { "files-now-" + it.first.lessonId + it.first.uri }) { (f, v) -> FileRow(f, v, offline(f), onMore = { onMore(f) }) { onOpen(f) } }
    }
    shown.groupBy { it.course.id }.forEach { (cid, group) ->
        item("files-h-$cid") {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(group.first().course.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${group.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(group, key = { "files-" + it.lessonId + it.uri }) { f -> FileRow(f, items[fileId(f.lessonId, f.uri)], offline(f), onMore = { onMore(f) }) { onOpen(f) } }
    }
}

/** How the files are listed, in a menu that grows from its button. */
@Composable
private fun SortMenu(sort: String, onSort: (String) -> Unit) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(Modifier.padding(end = 8.dp)) {
        androidx.compose.material3.IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
        app.obsi.core.ui.DrawerMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf("course" to "By course", "recent" to "Read last first", "name" to "By name").forEach { (id, label) ->
                app.obsi.core.ui.MenuItem(
                    text = { Text(label) }, onClick = { open = false; onSort(id) },
                    trailingIcon = if (sort == id) ({ Icon(Icons.Rounded.Check, null) }) else null,
                )
            }
        }
    }
}

@Composable
private fun FileRow(f: CourseFile, item: SavedVideo?, saved: Boolean, onMore: () -> Unit, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val words = item?.meta?.words ?: 0
    val frac = if (words > 0) (item!!.positionSec / words).toFloat().coerceIn(0f, 1f) else 0f
    val marks = item?.highlights?.size ?: 0
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).clip(RoundedCornerShape(16.dp)).combinedClickable(onLongClick = onMore, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(fileIcon(f.ext), null, tint = scheme.primary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(f.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val bits = buildList {
                if (f.title != f.lessonTitle) add(f.lessonTitle)
                add(f.ext.uppercase())
                if (frac > 0.01f) add("${(frac * 100).toInt()}% read")
                readTimes(item?.reads ?: 0).takeIf { it.isNotEmpty() }?.let(::add)
                readWhen(item?.playedAt ?: 0L).takeIf { it.isNotEmpty() }?.let(::add)
            }
            Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (frac > 0.01f) LinearProgressIndicator(progress = { frac }, modifier = Modifier.padding(top = 4.dp).fillMaxWidth(0.5f).height(3.dp).clip(RoundedCornerShape(2.dp)), drawStopIndicator = {})
        }
        if (marks > 0) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
            Icon(Icons.Rounded.BorderColor, null, Modifier.size(14.dp), tint = scheme.tertiary)
            Spacer(Modifier.width(3.dp))
            Text("$marks", style = MaterialTheme.typography.labelMedium, color = scheme.tertiary)
        }
        if (saved) Icon(Icons.Rounded.DownloadDone, "Saved for offline", Modifier.padding(start = 8.dp).size(16.dp), tint = scheme.onSurfaceVariant)
    }
}
