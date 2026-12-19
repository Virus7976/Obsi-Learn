package app.obsilearn.data

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*
import app.obsi.core.search.Words

enum class HitKind { Video, Highlight, Text, Playlist, Course, File }

/**
 * One row in the library search. A highlight hit carries the video it is in and the second it starts at,
 * so a tap can open the reader right there.
 */
data class Hit(
    val kind: HitKind,
    val title: String,
    val subtitle: String = "",
    /** Positions in [title] to draw bold. */
    val matched: List<Int> = emptyList(),
    val snippet: String? = null,
    val snippetMatch: IntRange? = null,
    val score: Double = 0.0,
    val videoId: String = "",
    val sec: Double = 0.0,
    /** Playlist id or channel address. */
    val ref: String = "",
    val color: Int = 0,
    /** A file's type, like "pdf", for a [HitKind.File]. */
    val ext: String = "",
)

/** Something with a name to find: a course, or a course's file. */
data class Named(val id: String, val title: String, val subtitle: String = "", val ref: String = "", val ext: String = "")

/**
 * Search over everything you saved, in the spirit of Obsidian's Omnisearch.
 * Type a few letters of a title, a channel, a tag, or a phrase you highlighted or wrote.
 * Skipped letters are forgiven in names. Several words must all match. `#word` looks only at tags and categories.
 * Case, accents and apostrophes do not count: "cafe" finds "Café", "dont" finds "don’t".
 */
object LibrarySearch {
    private const val MAX_HIGHLIGHTS = 40

    fun search(
        raw: String,
        videos: List<SavedVideo>,
        playlists: List<Playlist>,
        limit: Int = 90,
        /** Where a highlight is, for people: a time in a lesson, or how far into a file. */
        place: (SavedVideo, Double) -> String = { _, s -> Transcripts.formatTime(s) },
    ): List<Hit> {
        var q = raw.trim()
        if (q.isEmpty()) return emptyList()
        val tagsOnly = q.startsWith("#")
        if (tagsOnly) q = q.drop(1).trim()
        val tokens = Words.queryWords(q)
        if (tokens.isEmpty() && !tagsOnly) return emptyList()
        val out = ArrayList<Hit>()

        // ---- videos
        for (v in videos) {
            var total = 0.0
            var ok = true
            var at: List<Int> = emptyList()
            for (tk in tokens) {
                val inTitle = Words.fuzzyName(v.meta.title, tk)
                val inAuthor = Words.fuzzyName(v.meta.author, tk)
                val inTag = v.tags.any { Words.has(it, tk) } || Words.has(v.category, tk)
                // Letters spread over a title ("photo" in "Paul Conti: How to") count for less than the
                // word itself in the course name, so the lessons of "Photography" come first.
                val titleScore = inTitle?.let { if (Words.has(v.meta.title, tk)) it.score * 3 else it.score * 1.2 } ?: -1.0
                val authorScore = inAuthor?.let { it.score * 1.5 } ?: -1.0
                val best = when {
                    tagsOnly -> if (inTag) 120.0 else -1.0
                    inTitle != null && titleScore >= authorScore -> { if (tokens.size == 1) at = inTitle.at; titleScore }
                    inAuthor != null -> authorScore
                    inTag -> 90.0
                    else -> -1.0
                }
                if (best < 0) { ok = false; break }
                total += best
            }
            if (tokens.isEmpty() && tagsOnly) total = if (v.tags.isNotEmpty() || v.category.isNotBlank()) 50.0 else { ok = false; 0.0 }
            if (!ok) continue
            if (v.pinned) total += 6
            out += Hit(
                HitKind.Video, v.meta.title,
                listOf(v.meta.author, v.category).filter { it.isNotBlank() }.joinToString(" · "),
                at, score = total, videoId = v.meta.id,
            )
        }
        if (tagsOnly) {
            // Highlights with that tag too.
            for (v in videos) for (h in v.highlights) {
                if (h.tags.isEmpty() || !tokens.all { t -> h.tags.any { g -> Words.has(g, t) } }) continue
                out += Hit(
                    HitKind.Highlight, v.meta.title, place(v, h.startSec) + " · " + h.tags.joinToString(" ") { "#$it" },
                    snippet = h.text.ifBlank { h.note }.take(140), score = 80.0, videoId = v.meta.id, sec = h.startSec, color = h.color,
                )
            }
            return out.sortedByDescending { it.score }.take(limit)
        }

        // ---- highlights and notes
        val phrase = tokens.joinToString(" ")
        val marks = ArrayList<Hit>()
        for (v in videos) for (h in v.highlights) {
            if (h.text.isBlank() && h.note.isBlank()) continue
            val text = Words.fold(h.text)
            val note = Words.fold(h.note)
            // Who first said it counts too: "simpsons" finds a Simpsons line heard in a mix.
            val said = Words.fold(h.source?.name.orEmpty())
            // What AI wrote about it, when it has.
            val headline = Words.fold(h.headline)
            val about = Words.fold(h.about)
            if (!tokens.all { t -> text.has(t) || note.has(t) || said.has(t) || headline.has(t) || about.has(t) || h.tags.any { g -> Words.has(g, t) } }) continue
            var s = 40.0
            if (text.has(phrase) || note.has(phrase)) s += 120.0
            else if (headline.has(phrase)) s += 60.0
            if (tokens.any { note.has(it) }) s += 12.0
            // A word that starts a word beats one inside another: "art" finds "art" before "start".
            s += tokens.count { text.startsWord(it) || note.startsWord(it) } * 6.0
            s += tokens.sumOf { tk -> minOf(text.count(tk) + note.count(tk), 4) * 3.0 }
            // Where to show the match: the words, else the note, else what AI wrote. A match only in the tags has no place to mark.
            val from = listOf(text, note, headline, about).firstOrNull { f -> f.original.isNotBlank() && tokens.any { f.has(it) } }
                ?: if (h.text.isNotBlank()) text else note
            val snip = tokens.firstNotNullOfOrNull { from.find(it) }?.let { snippetAround(from.original, it) }
            marks += Hit(
                HitKind.Highlight, v.meta.title,
                place(v, h.startSec) + if (h.note.isNotBlank() && from === text) " · " + h.note.take(80) else "",
                snippet = snip?.first ?: from.original.take(140), snippetMatch = snip?.second, score = s,
                videoId = v.meta.id, sec = h.startSec, color = h.color,
            )
        }
        out += marks.sortedByDescending { it.score }.take(MAX_HIGHLIGHTS)

        // ---- playlists
        for (p in playlists) {
            var total = 0.0
            var ok = true
            for (tk in tokens) {
                val f = Words.fuzzyName(p.title, tk)
                if (f == null) { ok = false; break }
                total += f.score * 2.5
            }
            if (ok) out += Hit(HitKind.Playlist, p.title, "${p.videoIds.size} video${if (p.videoIds.size == 1) "" else "s"}", score = total, ref = p.id)
        }



        return out.sortedWith(compareByDescending<Hit> { it.score }.thenBy { it.title.lowercase() }).take(limit)
    }

    /**
     * Courses and course files whose name has every word typed, letters skipped forgiven. A course ranks
     * above its own lessons, which all carry its name.
     */
    fun named(raw: String, things: List<Named>, kind: HitKind, limit: Int = 20): List<Hit> {
        val q = raw.trim()
        if (q.isEmpty() || q.startsWith("#")) return emptyList()
        val tokens = Words.queryWords(q)
        return things.mapNotNull { n ->
            var total = 0.0
            var at: List<Int> = emptyList()
            for (tk in tokens) {
                val f = Words.fuzzyName(n.title, tk) ?: return@mapNotNull null
                if (tokens.size == 1) at = f.at
                total += f.score * (if (kind == HitKind.Course) 3.2 else 2.0)
            }
            Hit(kind, n.title, n.subtitle, at, score = total, videoId = n.id, ref = n.ref, ext = n.ext)
        }.sortedByDescending { it.score }.take(limit)
    }

    /** A short piece of [text] around [at], with the match marked by its range. */
    private fun snippetAround(text: String, at: IntRange): Pair<String, IntRange> {
        val i = at.first
        val from = (i - 50).coerceAtLeast(0)
        val to = (at.last + 1 + 100).coerceAtMost(text.length)
        val lead = if (from > 0) "…" else ""
        val s = lead + text.substring(from, to) + if (to < text.length) "…" else ""
        val start = lead.length + (i - from)
        return s to (start until start + (at.last + 1 - i))
    }
}
