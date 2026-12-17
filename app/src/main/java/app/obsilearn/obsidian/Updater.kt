package app.obsilearn.obsidian

import app.obsi.core.data.AppSettings
import app.obsi.core.obsidian.BuiltNote
import app.obsi.core.obsidian.NoteMerge
import app.obsilearn.data.SavedVideo

/**
 * Updates a note that already exists, the careful way: nothing you wrote is changed or removed.
 * The work is done in core's [NoteMerge], the same in every Obsi app.
 */
object Updater {
    /** The frontmatter as plain text values, by lower-case property name. A list is joined with commas. */
    fun readValues(text: String): Map<String, String> = NoteMerge.readValues(text)

    /** [replace] lists property ids whose new value should replace the one already in the note. */
    fun merge(existing: String, note: BuiltNote, video: SavedVideo, settings: AppSettings, replace: Set<String> = emptySet()): NoteMerge.Merged =
        NoteMerge.merge(existing, note, video, settings, NoteBuilder, replace)
}
