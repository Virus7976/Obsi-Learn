package app.obsilearn.ui

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.obsilearn.data.SavedVideo
import app.obsi.core.player.SongNotes as SharedSongNotes

/**
 * For a lesson with no transcript yet: write notes while it plays. The notes list is shared in
 * obsi-core; the part under it, making a transcript, is ObsiLearn's own.
 */
@Composable
fun SongNotes(video: SavedVideo, failure: String?, now: () -> Double, onSeek: (Double) -> Unit, onRetry: () -> Unit, onDeleted: ((app.obsi.core.data.Highlight) -> Unit)? = null) {
    val app = LocalApp.current
    val settings by app.settings.state.collectAsState()
    SharedSongNotes(
        itemId = video.meta.id,
        highlights = video.highlights,
        highlightColor = settings.highlightColor,
        heading = "No transcript yet",
        now = now,
        onSeek = onSeek,
        edit = { change -> app.library.edit(video.meta.id) { it.copy(highlights = change(it.highlights)) } },
        onDeleted = onDeleted,
    ) {
        val working by app.transcriber.progress.collectAsState()
        val p = working[video.meta.id]
        if (p == null) FilledTonalButton(onClick = { app.transcriber.start(listOf(video.meta.id)) }, shapes = ButtonDefaults.shapes()) { Text("Make a transcript") }
        else Text(
            if (p < 0f) "Waiting to make the transcript…" else "Making the transcript: ${(p * 100).toInt()}%",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
        )
        // Why the last try to make one failed, under the button.
        val failedNow by app.transcriber.failed.collectAsState()
        val why = failedNow[video.meta.id]
        if (p == null && why != null) Text(
            "The last try did not work. $why", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
        )
        if (failure?.startsWith("Could not read") == true) TextButton(onClick = onRetry) { Text("Read the subtitle file again") }
        if (!failure.isNullOrBlank()) Text(
            failure, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
