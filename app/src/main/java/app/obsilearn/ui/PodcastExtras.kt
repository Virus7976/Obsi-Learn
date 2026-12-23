package app.obsilearn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.obsilearn.data.Course
import app.obsilearn.data.PodcastSmarts
import app.obsilearn.data.ShowTrim
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.Lesson

/**
 * A show's Skip intro and outro: how many seconds of every episode to skip at the start and at the end.
 * While one of its episodes plays, "Here" takes the place you are at: play past the intro, then tap it.
 */
@Composable
fun TrimDialog(show: Course, onDismiss: () -> Unit) {
    val app = LocalApp.current
    val l by app.learn.state.collectAsState()
    val was = l.podcastTrim[show.id] ?: ShowTrim()
    var intro by remember(show.id) { mutableIntStateOf(was.intro) }
    var outro by remember(show.id) { mutableIntStateOf(was.outro) }
    val ps by app.player.state.collectAsState()
    // One of this show's episodes is loaded: its place can set the intro (near the start) or the outro (near the end).
    val mine = ps.videoId?.let { id -> show.lessons.any { it.id == id } } == true
    val at = ps.positionSec
    val dur = ps.durationSec
    fun save(t: ShowTrim) = app.learn.update { s ->
        s.copy(podcastTrim = if (t.isOff) s.podcastTrim - show.id else s.podcastTrim + (show.id to t))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Skip intro and outro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Skipped in every episode of ${show.title}, with Undo when it happens.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TrimRow("Intro", intro, here = if (mine && at in 1.0..PodcastSmarts.MAX_TRIM.toDouble()) at.toInt() else null) { intro = it }
                TrimRow(
                    "Outro", outro,
                    here = if (mine && dur > 0 && dur - at in 1.0..PodcastSmarts.MAX_TRIM.toDouble()) (dur - at).toInt() else null,
                ) { outro = it }
            }
        },
        confirmButton = { TextButton(onClick = { save(ShowTrim(intro, outro)); onDismiss() }) { Text("Save") } },
        dismissButton = {
            if (!was.isOff) TextButton(onClick = { save(ShowTrim()); onDismiss() }) { Text("Turn off") }
            else TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/** One amount: minus and plus in steps of 5 seconds, and Here when the place you are at fits. */
@Composable
private fun TrimRow(label: String, sec: Int, here: Int?, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (here != null) TextButton(onClick = { onChange(here.coerceIn(0, PodcastSmarts.MAX_TRIM)) }) { Text("Here") }
        IconButton(onClick = { onChange((sec - 5).coerceAtLeast(0)) }, enabled = sec > 0) { Icon(Icons.Rounded.Remove, "Less") }
        Text(
            PodcastSmarts.trimWords(sec), Modifier.widthIn(min = 44.dp).semantics { stateDescription = "$label: ${PodcastSmarts.trimWords(sec)}" },
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall,
        )
        IconButton(onClick = { onChange((sec + 5).coerceAtMost(PodcastSmarts.MAX_TRIM)) }, enabled = sec < PodcastSmarts.MAX_TRIM) { Icon(Icons.Rounded.Add, "More") }
    }
}

/** The smart queue's episodes, in order: see [PodcastSmarts.smartOrder]. [isNew] keeps the back catalogue of a show you just followed out. */
fun smartUpNext(shows: List<Show>, byId: Map<String, SavedVideo>, now: Long, isNew: (Show, Lesson) -> Boolean, limit: Int = 8): List<Pair<Show, Lesson>> {
    val showOf = HashMap<String, Show>()
    val lessonOf = HashMap<String, Lesson>()
    val eps = shows.flatMap { s ->
        s.episodes.take(40).mapNotNull { e ->
            val v = byId[e.id]
            val started = v != null && !v.done && v.positionSec >= 5
            if (!started && !isNew(s, e)) return@mapNotNull null
            showOf[e.id] = s; lessonOf[e.id] = e
            PodcastSmarts.Ep(e.id, s.course.id, e.published, v?.positionSec ?: 0.0, v?.playedAt ?: 0L, v?.done == true)
        }
    }
    val scores = shows.associate { s -> s.course.id to PodcastSmarts.showScore(s.episodes.mapNotNull { byId[it.id]?.doneAt?.takeIf { d -> d > 0 } }, now) }
    return PodcastSmarts.smartOrder(eps, scores, now, limit).mapNotNull { e -> showOf[e.id]?.let { s -> lessonOf[e.id]?.let { s to it } } }
}
