package app.obsilearn.data

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import kotlinx.serialization.Serializable

@Serializable
data class VideoMeta(
    val id: String,
    val title: String,
    val author: String,
    val description: String = "",
    val published: String = "",
    val durationSec: Int = 0,
    /** The lesson's own address, "obsilearn://lesson/<id>". Notes in your vault are matched to it. */
    val link: String = "",
    /** A picture for the lesson: the course cover. */
    val image: String = "",
    /** The course and module the lesson is in. [author] holds the course too, for the shared screens. */
    val course: String = "",
    val module: String = "",
    /** For a lesson's file: the lesson it belongs to. Blank for a lesson. */
    val parent: String = "",
    /** For a lesson's file: where the file is, and its type. */
    val file: String = "",
    val ext: String = "",
    /** For a lesson's file: how many words its text has, so a place reads as "40% in". */
    val words: Int = 0,
) {
    /** A PDF, page or document of a lesson, not a lesson itself. */
    val isFile: Boolean get() = file.isNotBlank()

    val url: String get() = link.ifBlank { "obsilearn://lesson/$id" }
    val thumb: String get() = image
}








@Serializable
data class SavedVideo(
    val meta: VideoMeta,
    val chapters: List<Chapter> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
    val positionSec: Double = 0.0,
    val pinned: Boolean = false,
    val updatedAt: Long = 0L,
    val clippedAt: Long = 0L,
    val tags: List<String> = emptyList(),
    val category: String = "",
    /** Empty = in the main library. Otherwise the video lives in that playlist only. */
    val playlistId: String = "",
    val addedAt: Long = 0L,
    /** Where the last clip of this video went, so it can be opened in Obsidian. */
    val noteVault: String = "",
    val notePath: String = "",
    /** What was filled in the last time this video was clipped. It comes back next time. */
    val lastClip: ClipMemo? = null,
    /** When you finished it, by hand or by watching it to the end. 0 means not done. */
    val doneAt: Long = 0L,
    /** Last time it played, so what you just watched comes first. */
    val playedAt: Long = 0L,
    /** For a file: how many times you read it to the end. */
    val reads: Int = 0,
    /** When it last became done or not done, so the newer change wins between phones. 0: not known. */
    val doneChangedAt: Long = 0L,
    /** Highlights removed here, by id, with when: so a removal reaches the other phones instead of coming back. */
    val goneHighlights: Map<String, Long> = emptyMap(),
) {
    val done: Boolean get() = doneAt > 0

    /** When done or not done was last set: the stamp, or for older data the day it was done. */
    val doneChanged: Long get() = maxOf(doneChangedAt, doneAt)

    /** Where to start. A video you finished starts over, so it does not end again in a few seconds. */
    val resumeSec: Double
        get() = if (meta.durationSec > 0 && positionSec >= meta.durationSec - 10) 0.0 else positionSec
}

/** How long a removal mark of a highlight is kept: long after every phone has synced it. */
private const val KEEP_GONE_MS = 180L * 24 * 60 * 60 * 1000

/**
 * [new] with removal marks for the highlights it no longer has from [old], and without marks for any
 * that came back (an undo). So a removal reaches the other phones, and an undone one does not.
 */
fun withGoneMarks(old: SavedVideo?, new: SavedVideo, now: Long): SavedVideo {
    if (old == null || old.highlights === new.highlights) return new
    val have = new.highlights.mapTo(HashSet()) { it.id }
    val removed = old.highlights.filter { it.id !in have }.map { it.id }
    val back = new.goneHighlights.keys.filter { it in have }
    if (removed.isEmpty() && back.isEmpty()) return new
    return new.copy(goneHighlights = new.goneHighlights - back.toSet() + removed.associateWith { now })
}

/**
 * Two phones' copies of one lesson, joined, so a highlight made on one phone is never wiped because the
 * other phone played the lesson later. Highlights are joined by id: the newer copy's version of each wins,
 * and a removal mark wins over both. The place comes from the copy that played last, done or not done from
 * the copy that changed it last, and the rest from [newer]. The same on every phone, whichever runs it.
 */
fun combineLessons(newer: SavedVideo, older: SavedVideo): SavedVideo {
    val gone = HashMap(older.goneHighlights).apply { newer.goneHighlights.forEach { (id, at) -> if (at > (this[id] ?: 0L)) this[id] = at } }
    val cutoff = maxOf(newer.updatedAt, older.updatedAt, newer.playedAt, older.playedAt) - KEEP_GONE_MS
    gone.entries.removeAll { it.value < cutoff }
    val newerIds = newer.highlights.mapTo(HashSet()) { it.id }
    val onlyOlder = older.highlights.filter { it.id !in newerIds && it.id !in gone }
    val kept = newer.highlights.filter { it.id !in gone }
    val highlights = if (onlyOlder.isEmpty()) kept else (kept + onlyOlder).sortedWith(compareBy({ it.startSec }, { it.id }))
    val place = if (older.playedAt > newer.playedAt) older else newer
    val clip = if (older.clippedAt > newer.clippedAt) older else newer
    val done = if (older.doneChanged > newer.doneChanged) older else newer
    return newer.copy(
        highlights = if (highlights == newer.highlights) newer.highlights else highlights,
        goneHighlights = gone,
        positionSec = place.positionSec,
        playedAt = place.playedAt,
        doneAt = done.doneAt,
        doneChangedAt = done.doneChangedAt,
        reads = maxOf(newer.reads, older.reads),
        clippedAt = clip.clippedAt,
        noteVault = clip.noteVault,
        notePath = clip.notePath,
        lastClip = clip.lastClip ?: newer.lastClip,
        addedAt = listOf(newer.addedAt, older.addedAt).filter { it > 0 }.minOrNull() ?: 0L,
    )
}

/**
 * What sync brings in ([incoming], the list as it should be), put over the list as it is now ([now]).
 * A lesson changed here meanwhile is joined with sync's copy ([combineLessons], sync's copy as the newer),
 * so a highlight made while sync was reading the vault stays.
 */
fun mergeIncoming(now: List<SavedVideo>, incoming: List<SavedVideo>): List<SavedVideo> {
    val mine = now.associateBy { it.meta.id }
    return incoming.map { theirs ->
        val m = mine[theirs.meta.id]
        if (m == null || m === theirs || m == theirs) theirs else combineLessons(theirs, m)
    }
}

/** A lesson without what changes every few seconds while it plays, for deciding when to write the sync file. */
fun quietForSync(v: SavedVideo): SavedVideo = v.copy(positionSec = 0.0, playedAt = 0L, updatedAt = 0L)

/** Where a highlight is, for people: a time in a lesson, or how far in for a file ("40% in"). */
fun placeLabel(meta: VideoMeta?, at: Double): String {
    if (meta?.isFile == true) {
        val pct = if (meta.words > 0) (at * 100 / meta.words).toInt().coerceIn(0, 100) else -1
        return when { pct < 0 -> meta.ext.uppercase(); pct < 1 -> "Start of the " + meta.ext.uppercase(); else -> "$pct% in" }
    }
    return Transcripts.formatTime(at)
}

/** A lesson's date from the feed, as a note's property wants it: 2024-03-09. Blank when not known. */
fun publishedDate(ms: Long): String =
    if (ms <= 0) "" else java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()

/** How far through an item is, 0..1: by time for a lesson, by words for a file. */
fun SavedVideo.fraction(): Float = when {
    meta.isFile -> if (meta.words > 0) (positionSec / meta.words).toFloat().coerceIn(0f, 1f) else 0f
    meta.durationSec > 0 -> (positionSec / meta.durationSec).toFloat().coerceIn(0f, 1f)
    else -> 0f
}

/**
 * What search and review look at, without the place you are at. Playing moves the place every few seconds,
 * and that alone must not run a search or the review count again.
 */
fun List<SavedVideo>.contentKey(): List<Any> = map { listOf(it.meta, System.identityHashCode(it.highlights), it.tags, it.doneAt > 0, it.playlistId, it.pinned) }

/** How many times to halve a picture of [w] x [h] so its longer side is at most [maxSide]: 1, 2, 4, 8... */
fun sampleSize(w: Int, h: Int, maxSide: Int): Int {
    if (w <= 0 || h <= 0 || maxSide <= 0) return 1
    var n = 1
    while (maxOf(w, h) / (n * 2) >= maxSide) n *= 2
    return n
}
