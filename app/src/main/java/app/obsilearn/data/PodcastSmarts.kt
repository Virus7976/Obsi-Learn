package app.obsilearn.data

import app.obsi.core.data.Chapter
import app.obsi.core.player.SkipPart
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

/** How much of each episode of one show is skipped: the intro at the start, the outro at the end, in seconds. */
@Serializable
data class ShowTrim(val intro: Int = 0, val outro: Int = 0) {
    val isOff: Boolean get() = intro <= 0 && outro <= 0
}

/**
 * The podcast smarts, with no Android in them so they can be tested:
 * - the parts of an episode its show's trim skips,
 * - the order of the smart queue (shows you finish most come first),
 * - the daily digest of new episodes,
 * - chapters from a feed's chapters file (Podcasting 2.0).
 */
object PodcastSmarts {
    const val INTRO = "intro"
    const val OUTRO = "outro"

    /** The most a trim may be: past five minutes is not an intro or an outro any more. */
    const val MAX_TRIM = 300

    /** What the skip notice says. */
    fun notice(kind: String): String = if (kind == OUTRO) "Skipped the outro" else "Skipped the intro"

    /**
     * The parts of an episode of [durationSec] that [trim] skips. The outro runs to the very end, so the
     * episode ends there and the next one starts as if it had played out. An episode too short for both
     * keeps its middle: nothing is skipped when the two would meet.
     */
    fun skipParts(trim: ShowTrim?, durationSec: Double): List<SkipPart> {
        if (trim == null || trim.isOff) return emptyList()
        val intro = trim.intro.coerceIn(0, MAX_TRIM).toDouble()
        val outro = trim.outro.coerceIn(0, MAX_TRIM).toDouble()
        val out = ArrayList<SkipPart>(2)
        if (intro >= 1) out += SkipPart(0.0, intro, INTRO)
        if (outro >= 1 && durationSec > 0) {
            val from = durationSec - outro
            // A minute of the episode must be left between them, or it is not an outro.
            if (from > intro + 60) out += SkipPart(from, durationSec, OUTRO)
        }
        return out
    }

    /**
     * Where an episode starts when you open it: your place, but never inside the intro you skip.
     * A fresh start (0) is left alone: the skip itself jumps, with its notice and Undo.
     */
    fun startPast(trim: ShowTrim?, placeSec: Double): Double {
        val intro = trim?.intro?.coerceIn(0, MAX_TRIM) ?: 0
        return if (intro > 0 && placeSec > 1.5 && placeSec < intro) intro.toDouble() else placeSec
    }

    /** "Skip 30 s", "Skip 1:30": a trim's amount for its row. */
    fun trimWords(sec: Int): String = when {
        sec <= 0 -> "Off"
        sec < 60 -> "$sec s"
        else -> "%d:%02d".format(sec / 60, sec % 60)
    }

    // ---------- the smart queue ----------

    /** One episode, as the queue sees it. [startedSec] is where you stopped; [playedAt] when it last played. */
    data class Ep(val id: String, val show: String, val published: Long, val startedSec: Double = 0.0, val playedAt: Long = 0L, val done: Boolean = false)

    /** Half the weight every this many days: a show you loved last year counts less than one you play now. */
    const val HALF_LIFE_DAYS = 30.0

    /** Older than this and not started: left out of the smart queue, it is the back catalogue. */
    const val FRESH_DAYS = 45L

    /**
     * How much you like a show, from when you finished its episodes ([doneAts], clock ms). Each finish counts
     * one, halved every [HALF_LIFE_DAYS]. Ten episodes last month beat two this week, but not by much.
     */
    fun showScore(doneAts: List<Long>, now: Long): Double {
        val day = 86_400_000.0
        return doneAts.filter { it in 1..now }.sumOf { at -> Math.pow(0.5, (now - at) / day / HALF_LIFE_DAYS) }
    }

    /**
     * The smart queue: what to listen to next across every show.
     * - Episodes you started come first, the one you played last on top.
     * - Then unplayed ones, the shows you finish most first, taking turns: one from each show, newest first,
     *   then a second round. So a show that puts out five a day does not bury the others.
     * - Played ones, and old ones never started, are left out.
     */
    fun smartOrder(eps: List<Ep>, scores: Map<String, Double>, now: Long, limit: Int = 30): List<Ep> {
        val freshFrom = now - FRESH_DAYS * 86_400_000L
        val started = eps.filter { !it.done && it.startedSec >= 5 }.sortedByDescending { it.playedAt }
        val startedIds = started.mapTo(HashSet()) { it.id }
        val unplayed = eps.filter { !it.done && it.id !in startedIds && it.published >= freshFrom }
        val byShow = unplayed.groupBy { it.show }.mapValues { (_, l) -> ArrayDeque(l.sortedByDescending { it.published }) }
        // Liked shows first; between equals, the one with the newest episode.
        val showOrder = byShow.keys.sortedWith(
            compareByDescending<String> { scores[it] ?: 0.0 }.thenByDescending { byShow.getValue(it).firstOrNull()?.published ?: 0L }.thenBy { it },
        )
        val turns = ArrayList<Ep>()
        while (turns.size + started.size < limit) {
            var took = false
            for (s in showOrder) {
                val q = byShow.getValue(s)
                if (q.isNotEmpty()) { turns += q.removeFirst(); took = true }
                if (turns.size + started.size >= limit) break
            }
            if (!took) break
        }
        return (started + turns).take(limit)
    }

    // ---------- the daily digest ----------

    /** One new episode for the digest. */
    data class NewEp(val show: String, val title: String, val id: String, val published: Long)

    /**
     * The episodes that came out since the last digest ([since]), not played, and out after you followed the
     * show ([followed], by show title, clock ms). Newest first.
     */
    fun digest(all: List<NewEp>, since: Long, followed: Map<String, Long>, played: (String) -> Boolean): List<NewEp> =
        all.filter { e -> e.published > since && e.published > (followed[e.show] ?: 0L) && !played(e.id) }
            .distinctBy { it.id }
            .sortedByDescending { it.published }

    /**
     * Where the next digest starts counting from. Moved on only when this one is sure of what it told: a scan that
     * finished ([scanned]) with nothing new, or with its notice [posted], moves it to [now]; a notice posted from a
     * scan cut short moves it only to the newest episode it showed, so a show not read in time is told next time.
     * Nothing posted (notices off, or it failed) keeps [old], so nothing is skipped unseen.
     */
    fun nextDigestAt(old: Long, now: Long, scanned: Boolean, shown: List<NewEp>, posted: Boolean): Long = when {
        shown.isEmpty() -> if (scanned) now else old
        !posted -> old
        scanned -> now
        else -> maxOf(old, shown.maxOf { it.published })
    }

    /** The notification's title: "1 new episode", "4 new episodes". */
    fun digestTitle(n: Int): String = if (n == 1) "1 new episode" else "$n new episodes"

    /** Its short line: the shows, by name, the first few. "From Hard Fork, Huberman Lab and 2 more". */
    fun digestLine(eps: List<NewEp>): String {
        val shows = eps.map { it.show }.distinct()
        return when (shows.size) {
            0 -> ""
            1 -> "From ${shows[0]}"
            2 -> "From ${shows[0]} and ${shows[1]}"
            3 -> "From ${shows[0]}, ${shows[1]} and ${shows[2]}"
            else -> "From ${shows[0]}, ${shows[1]} and ${shows.size - 2} more"
        }
    }

    /** The lines of the expanded notification: "Show: Title", at most [max]. */
    fun digestLines(eps: List<NewEp>, max: Int = 6): List<String> = eps.take(max).map { "${it.show}: ${it.title}" }

    // ---------- chapters ----------

    /**
     * Chapters from a Podcasting 2.0 chapters file:
     * {"version":"1.2.0","chapters":[{"startTime":0,"title":"Intro"},{"startTime":95.5,"title":"News"}]}.
     * Chapters marked "toc": false (pictures only) and ones with no title are left out. Bad text gives none.
     */
    fun parseChapters(json: String): List<Chapter> = runCatching {
        val root = Json.parseToJsonElement(json) as? JsonObject ?: return emptyList()
        val list = root["chapters"] as? JsonArray ?: return emptyList()
        list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            if (o["toc"]?.jsonPrimitive?.booleanOrNull == false) return@mapNotNull null
            val start = o["startTime"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val title = o["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isEmpty() || start < 0) null else Chapter(start, title)
        }.sortedBy { it.start }.distinctBy { (it.start * 10).toLong() }
    }.getOrDefault(emptyList())
}
