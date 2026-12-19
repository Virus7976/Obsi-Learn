package app.obsilearn.obsidian

import app.obsilearn.ObsiLearnApp
import app.obsilearn.data.SavedVideo
import app.obsi.core.data.Transcripts
import app.obsi.core.data.ClipMemo
import app.obsi.core.data.ClipTemplate
import app.obsi.core.obsidian.AutoSave
import app.obsi.core.obsidian.BuiltNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Saves a lesson's highlights to Obsidian by itself (Settings > Obsidian). Nothing opens, nothing is asked.
 * The rules are in core's [AutoSave], the same in every Obsi app.
 */
object AutoClip {
    /** False when [run] gave back a skip or a failure, so it should be tried again later. */
    fun worked(message: String?): Boolean = AutoSave.worked(message)

    /**
     * A short sentence to show, or null when there was nothing to do.
     * [onlyExisting]: add what is missing to the note this lesson already has. Never makes a new note.
     */
    suspend fun run(app: ObsiLearnApp, id: String, onlyExisting: Boolean = false): String? {
        val video = withContext(Dispatchers.IO) { app.library.get(id) } ?: return null
        return AutoSave.run(app.applicationContext, app.settings.value, app.vaults, Item(app, video), onlyExisting)
    }

    private class Item(private val app: ObsiLearnApp, private val video: SavedVideo) : AutoSave.Item {
        private val s = app.settings.value
        private val lines by lazy { app.library.loadTranscript(video.meta.id)?.let { Transcripts.toLines(it.cues, s.lineLength, video.chapters) }.orEmpty() }
        override val highlights get() = video.highlights
        override val lastClip get() = video.lastClip
        override val notePath get() = video.notePath
        override val noteVault get() = video.noteVault
        override val url get() = video.meta.url
        override val title get() = video.meta.title
        override val itemId get() = video.meta.id
        override fun build(template: ClipTemplate, overrides: Map<String, String>, name: String?, folder: String?, vault: String?): BuiltNote =
            NoteBuilder.build(template, video, lines, s, overrides, name, folder, vault)
        override fun merge(old: String, note: BuiltNote) = Updater.merge(old, note, video, s, emptySet())
        override fun touched() { app.library.edit(video.meta.id) { it.copy(clippedAt = System.currentTimeMillis()) } }
        override fun saved(vault: String, notePath: String, memo: ClipMemo) {
            app.library.edit(video.meta.id) { it.copy(noteVault = vault, notePath = notePath, clippedAt = System.currentTimeMillis(), lastClip = memo) }
        }
    }
}
