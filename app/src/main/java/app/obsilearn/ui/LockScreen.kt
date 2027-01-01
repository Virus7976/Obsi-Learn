package app.obsilearn.ui

import app.obsi.core.data.Cue
import app.obsi.core.data.Highlight
import app.obsi.core.ui.LockItem
import app.obsi.core.ui.LockPlaying
import app.obsi.core.ui.LockScreenHost
import kotlinx.coroutines.flow.map
import app.obsi.core.player.PlayerState
import app.obsi.core.player.QuickHighlight
import app.obsilearn.ObsiLearnApp

/** Ties the app's player and library to the shared lock screen and Highlight button in obsi-core. */
class AppLockHost(private val app: ObsiLearnApp) : LockScreenHost {
    override val settings get() = app.settings
    override val locked get() = app.player.locked
    override fun setLocked(on: Boolean) = app.player.setLocked(on)
    override val playing = app.player.state.map { it.toLock() }
    override val playingNow get() = app.player.state.value.toLock()
    override fun skip(deltaSec: Double) { app.player.skip(deltaSec) }
    // Previous and Next between songs in the queue, on the lock screen player.
    override val queuePlayer get() = app.player
    override fun seekTo(sec: Double) = app.player.seekTo(sec)
    override fun toggle() { app.player.toggle() }
    override val library get() = app.library.videos
    override fun item(id: String) = app.library.get(id)?.let { LockItem(it.meta.title, it.meta.author, it.chapters, it.highlights) }
    override fun cues(id: String): List<Cue>? = app.library.loadTranscript(id)?.cues
    override fun editHighlights(id: String, change: (List<Highlight>) -> List<Highlight>) =
        app.library.edit(id) { it.copy(highlights = change(it.highlights)) }
    override fun art(id: String): String? = app.library.get(id)?.meta?.image?.ifBlank { null }
    override fun quickHighlight(): String = QuickHighlight.run(this)
    override fun transcriptStamp(id: String): Long = app.library.transcriptStamp(id)

    private fun PlayerState.toLock() = LockPlaying(videoId, title, author, playing, positionSec, durationSec)
}
