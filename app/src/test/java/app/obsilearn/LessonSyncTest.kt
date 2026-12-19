package app.obsilearn

import app.obsi.core.data.AppSettings
import app.obsi.core.data.Highlight
import app.obsi.core.data.storeJson
import app.obsi.core.share.SyncEntry
import app.obsi.core.share.SyncFile
import app.obsi.core.share.SyncMerge
import app.obsi.core.share.SyncState
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.VideoMeta
import app.obsilearn.data.combineLessons
import app.obsilearn.data.mergeIncoming
import app.obsilearn.data.quietForSync
import app.obsilearn.data.withGoneMarks
import app.obsilearn.obsidian.NoteBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Highlights made on two phones, or while sync runs, are never lost; a file's highlight reads in Clips. */
class LessonSyncTest {
    private val meta = VideoMeta("l1", "Intro", "Course", durationSec = 600)
    private fun hl(id: String, at: Double, text: String = "words $id") = Highlight(id, at, at + 5, text)
    private fun ids(v: SavedVideo) = v.highlights.map { it.id }.toSet()
    private fun encode(v: SavedVideo) = storeJson.encodeToJsonElement(SavedVideo.serializer(), v)
    private fun decode(e: kotlinx.serialization.json.JsonElement) = storeJson.decodeFromJsonElement(SavedVideo.serializer(), e)

    // ---- two phones' copies of one lesson ----

    @Test fun twoCopiesKeepBothPhonesHighlights() {
        // Phone A highlighted at 10s and played the lesson last; phone B highlighted at 50s earlier.
        val a = SavedVideo(meta, highlights = listOf(hl("a1", 10.0)), positionSec = 300.0, playedAt = 2_000L)
        val b = SavedVideo(meta, highlights = listOf(hl("b1", 50.0)), positionSec = 100.0, playedAt = 1_000L)
        for (joined in listOf(combineLessons(a, b), combineLessons(b, a))) {
            assertEquals(setOf("a1", "b1"), ids(joined))
            // The place is the one played last, whichever copy came first.
            assertEquals(300.0, joined.positionSec, 0.0)
            assertEquals(2_000L, joined.playedAt)
        }
    }

    @Test fun theNewerCopysVersionOfAHighlightWins() {
        val newer = SavedVideo(meta, highlights = listOf(hl("h", 10.0).copy(note = "new note")))
        val older = SavedVideo(meta, highlights = listOf(hl("h", 10.0).copy(note = "old note")))
        assertEquals("new note", combineLessons(newer, older).highlights.single().note)
    }

    @Test fun aRemovedHighlightDoesNotComeBackFromTheOtherPhone() {
        val both = SavedVideo(meta, highlights = listOf(hl("keep", 10.0), hl("gone", 20.0)), playedAt = 1_000L)
        val removedHere = withGoneMarks(both, both.copy(highlights = listOf(hl("keep", 10.0))), now = 1_500L)
        assertEquals(setOf("gone"), removedHere.goneHighlights.keys)
        assertEquals(setOf("keep"), ids(combineLessons(both, removedHere)))
        assertEquals(setOf("keep"), ids(combineLessons(removedHere, both)))
        // An undo brings it back and takes the mark away.
        val undone = withGoneMarks(removedHere, removedHere.copy(highlights = both.highlights), now = 1_600L)
        assertTrue(undone.goneHighlights.isEmpty())
    }

    @Test fun doneComesFromTheCopyThatChangedItLast() {
        val doneOnA = SavedVideo(meta, doneAt = 5_000L, doneChangedAt = 5_000L, playedAt = 1_000L)
        val undoneOnB = SavedVideo(meta, doneAt = 0L, doneChangedAt = 6_000L, playedAt = 2_000L)
        assertFalse(combineLessons(doneOnA, undoneOnB).done)
        assertFalse(combineLessons(undoneOnB, doneOnA).done)
    }

    @Test fun theVaultSyncJoinsTwoPhonesCopies() {
        // Through core's merge, as DeviceSync runs it with ObsiLearn's combine.
        val mine = SavedVideo(meta, highlights = listOf(hl("a1", 10.0)), playedAt = 2_000L)
        val theirs = SavedVideo(meta, highlights = listOf(hl("b1", 50.0)), playedAt = 3_000L)
        val remote = SyncFile(device = "b", items = mapOf("l1" to SyncEntry(500L, encode(theirs))))
        val r = SyncMerge.merge(SyncState(), mapOf("l1" to encode(mine)), listOf(remote), 10_000L) { newer, older ->
            encode(combineLessons(decode(newer), decode(older)))
        }
        val joined = decode(assertNotNullAndGet(r.changed["l1"]))
        assertEquals(setOf("a1", "b1"), ids(joined))
    }

    private fun <T> assertNotNullAndGet(t: T?): T { assertNotNull(t); return t!! }

    // ---- a highlight made while sync is reading the vault ----

    @Test fun replaceAllDuringSyncKeepsAConcurrentHighlight() {
        // Sync read the library with h1, then the vault gave another phone's h3. Meanwhile h2 was made here.
        val now = listOf(SavedVideo(meta, highlights = listOf(hl("h1", 10.0), hl("h2", 20.0))))
        val incoming = listOf(SavedVideo(meta, highlights = listOf(hl("h1", 10.0), hl("h3", 30.0))))
        val merged = mergeIncoming(now, incoming)
        assertEquals(setOf("h1", "h2", "h3"), ids(merged.single()))
    }

    @Test fun syncEditKeepsAConcurrentHighlight() {
        // The way DeviceSync calls Library.syncEdit: core's applyTo on the list as it is now, then the join.
        val seenCopy = SavedVideo(meta, highlights = listOf(hl("h1", 10.0)))
        val seen = mapOf("l1" to encode(seenCopy))
        val fromSync = mapOf("l1" to seenCopy.copy(highlights = listOf(hl("h1", 10.0), hl("h3", 30.0))))
        val now = listOf(seenCopy.copy(highlights = listOf(hl("h1", 10.0), hl("h2", 20.0))))
        val step = SyncMerge.applyTo(now, { it.meta.id }, { encode(it) }, seen, fromSync, emptySet())
        val result = mergeIncoming(now, step).single()
        assertTrue(ids(result).toString(), "h2" in ids(result))
        // Untouched here: sync's copy goes in.
        val untouched = SyncMerge.applyTo(listOf(seenCopy), { it.meta.id }, { encode(it) }, seen, fromSync, emptySet())
        assertEquals(setOf("h1", "h3"), ids(mergeIncoming(listOf(seenCopy), untouched).single()))
    }

    @Test fun playingAloneDoesNotRewriteTheSyncFile() {
        val a = SavedVideo(meta, highlights = listOf(hl("h", 1.0)), positionSec = 10.0, playedAt = 1L)
        assertEquals(quietForSync(a), quietForSync(a.copy(positionSec = 99.0, playedAt = 2L)))
    }

    // ---- a file's highlight in the note, as Clips reads it ----

    /** Copied from obsi-clips src/parse.ts: ObsiRead's link back, [↗](link) or [Chapter 7 ↗](link). */
    private val arrowLink = Regex("""\s*\[(?:([^\]\n]*?)\s+)?↗\]\(([^)\s]*)\)""")

    private val file = VideoMeta("f1", "Notes", "Course", parent = "l1", file = "content://x/notes.pdf", ext = "pdf", words = 1000)

    @Test fun aFileEntryMatchesClipsArrowLink() {
        val h = hl("h", 400.0, "some words")
        val timed = AppSettings(highlightFormat = "> {text}\n> [{time}]({link})")
        val md = NoteBuilder.highlightEntry(SavedVideo(meta = file, highlights = listOf(h)), h, timed)
        val first = md.lineSequence().first()
        assertTrue(md, first.startsWith("> ") && "some words" in first)
        assertFalse(md, md.contains("\n> ["))
        val m = arrowLink.find(first)
        assertNotNull(md, m)
        assertEquals("40% in", m!!.groupValues[1])
        assertEquals("obsilearn://file/f1?t=400", m.groupValues[2])
        // The start of a file names itself the same way.
        val start = hl("s", 3.0, "first words")
        val md2 = NoteBuilder.highlightEntry(SavedVideo(meta = file, highlights = listOf(start)), start, timed)
        assertEquals("Start of the PDF", arrowLink.find(md2)!!.groupValues[1])
    }

    @Test fun aLessonEntryKeepsItsTimeLine() {
        val h = hl("h", 400.0, "some words")
        val timed = AppSettings(highlightFormat = "> {text}\n> [{time}]({link})")
        val md = NoteBuilder.highlightEntry(SavedVideo(meta = meta, highlights = listOf(h)), h, timed)
        assertTrue(md, md.contains("\n> [6:40](obsilearn://lesson/l1?t=400)"))
        assertFalse(md, md.contains("↗"))
    }

    @Test fun fileFormatOnlyChangesTheTimeLink() {
        assertEquals("> {text} [↗]({link})", NoteBuilder.fileFormat("> {text}\n> [{time}]({link})"))
        assertEquals("> {text} [↗]({link})", NoteBuilder.fileFormat("> {text} [{time}]({link})"))
        assertEquals("> {text} [↗]({link})", NoteBuilder.fileFormat("> {text} [↗]({link})"))
        assertEquals("{text} at {time}", NoteBuilder.fileFormat("{text} at {time}"))
    }
}
