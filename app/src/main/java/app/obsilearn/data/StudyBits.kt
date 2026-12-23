package app.obsilearn.data

import app.obsi.core.data.Chapter
import app.obsi.core.data.Highlight
import app.obsi.core.data.Transcripts

/** A time link put into a note where the cursor is. Pure, so it can be tested. */
object NoteTime {
    /** The link: "[3:12](obsilearn://lesson/<id>?t=192)". Tapped in Obsidian or here, it opens the lesson there. */
    fun link(lessonId: String, sec: Double): String =
        "[" + Transcripts.formatTime(sec) + "](obsilearn://lesson/" + lessonId + "?t=" + sec.toInt().coerceAtLeast(0) + ")"

    /**
     * [text] with [insert] put over the selection [start]..[end], with a space on each side where the words
     * would otherwise touch. Gives the new text and where the cursor goes (just after it).
     */
    fun insert(text: String, start: Int, end: Int, insert: String): Pair<String, Int> {
        val a = start.coerceIn(0, text.length)
        val b = end.coerceIn(a, text.length)
        val before = text.substring(0, a)
        val after = text.substring(b)
        val lead = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        val trail = if (after.isEmpty() || !after.first().isWhitespace()) " " else ""
        val put = lead + insert + trail
        return (before + put + after) to (before.length + put.length)
    }
}

/**
 * A lesson's study sheet: its highlights and notes in the order they are said, under the chapter they are
 * in. Pure, so it can be tested.
 */
object StudySheet {
    sealed class Row {
        data class Heading(val title: String, val start: Double) : Row()
        data class Note(val h: Highlight) : Row()
    }

    /** What counts: a highlight with words or a note. */
    fun kept(hs: List<Highlight>): List<Highlight> = hs.filter { it.text.isNotBlank() || it.note.isNotBlank() }.sortedWith(compareBy({ it.startSec }, { it.id }))

    /**
     * The rows: a chapter heading before the first note in it. Notes before the first chapter have none.
     * [all] keeps highlights with no words and no note too (a picture), for a list you edit.
     */
    fun rows(hs: List<Highlight>, chapters: List<Chapter>, all: Boolean = false): List<Row> {
        val ch = chapters.sortedBy { it.start }
        val out = ArrayList<Row>()
        var at = -1
        val list = if (all) hs.sortedWith(compareBy({ it.startSec }, { it.id })) else kept(hs)
        for (h in list) {
            val i = ch.indexOfLast { it.start <= h.startSec + 0.01 }
            if (i >= 0 && i != at) { out += Row.Heading(ch[i].title, ch[i].start); at = i }
            out += Row.Note(h)
        }
        return out
    }

    /** "6 notes, 3 with your words": the sheet's line under its title. */
    fun countWords(hs: List<Highlight>): String {
        val k = kept(hs)
        val noted = k.count { it.note.isNotBlank() }
        val n = if (k.size == 1) "1 highlight" else "${k.size} highlights"
        return if (noted == 0) n else "$n, $noted with your notes"
    }
}

/**
 * "Where was I": the row of a lesson in the course page's list, counted the way the page lays it out, so the
 * list can glide there. Pure, so it can be tested.
 */
object CourseJump {
    /** One module as the page shows it: its lessons, whether it is open, and whether a Files row follows. */
    data class Shown(val lessonIds: List<String>, val open: Boolean, val hasFiles: Boolean)

    /**
     * The index of [lessonId] in the list: the head and the fold row first when shown, then each module's
     * header, its lessons when open, and its Files row. Null when the lesson is not shown (its module is shut).
     */
    fun index(modules: List<Shown>, lessonId: String, head: Boolean, fold: Boolean): Int? {
        var i = (if (head) 1 else 0) + (if (fold) 1 else 0)
        for (m in modules) {
            i++ // the module's header
            if (m.open) {
                val at = m.lessonIds.indexOf(lessonId)
                if (at >= 0) return i + at
                i += m.lessonIds.size
                if (m.hasFiles) i++
            } else if (lessonId in m.lessonIds) return null
        }
        return null
    }
}
