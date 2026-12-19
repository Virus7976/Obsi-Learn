package app.obsilearn

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import app.obsi.core.data.Highlight
import app.obsilearn.data.HitKind
import app.obsilearn.data.LibrarySearch
import app.obsi.core.data.Playlist
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.VideoMeta
import app.obsilearn.ui.matchesQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySearchTest {
    private val stoic = SavedVideo(
        VideoMeta("aaaaaaaaaaa", "Marcus Aurelius on Stoic Habits", "Bygone Philosophy"),
        highlights = listOf(
            Highlight("h1", 60.0, 70.0, "You have power over your mind, not outside events", "my favourite line", 0),
            Highlight("h2", 90.0, 95.0, "", "the bass drops here", 1),
        ),
        tags = listOf("productivity"), category = "Learning",
    )
    private val other = SavedVideo(VideoMeta("bbbbbbbbbbb", "How to cook rice", "Kitchen"))
    private val videos = listOf(stoic, other)

    @Test fun skippedLettersStillFindATitle() {
        val hits = LibrarySearch.search("mrcs stc", videos, emptyList())
        assertEquals("Marcus Aurelius on Stoic Habits", hits.first { it.kind == HitKind.Video }.title)
    }

    @Test fun theCourseNameBeatsLettersSpreadOverATitle() {
        val spread = SavedVideo(VideoMeta("ccccccccccc", "Dr. Paul Conti: How to Build Relationships", "Huberman Lab"))
        val lesson = SavedVideo(VideoMeta("ddddddddddd", "A simple edit", "Photography Basics"))
        val hits = LibrarySearch.search("photo", listOf(spread, lesson), emptyList()).filter { it.kind == HitKind.Video }
        assertEquals("A simple edit", hits.first().title)
    }

    @Test fun aPhraseYouHighlightedIsFoundAndOpensAtItsSecond() {
        val hit = LibrarySearch.search("power over your mind", videos, emptyList()).first()
        assertEquals(HitKind.Highlight, hit.kind)
        assertEquals(60.0, hit.sec, 0.0)
        assertEquals("aaaaaaaaaaa", hit.videoId)
    }

    @Test fun aTimedNoteWithNoWordsIsFoundByItsNote() {
        val hit = LibrarySearch.search("bass", videos, emptyList()).first { it.kind == HitKind.Highlight }
        assertEquals(90.0, hit.sec, 0.0)
        assertEquals("the bass drops here", hit.snippet)
    }

    @Test fun everyWordMustMatch() {
        assertTrue(LibrarySearch.search("power rice", videos, emptyList()).none { it.kind == HitKind.Highlight })
    }

    @Test fun hashLooksOnlyAtTags() {
        val hits = LibrarySearch.search("#product", videos, emptyList())
        assertEquals(listOf(HitKind.Video), hits.map { it.kind })
        assertEquals("Marcus Aurelius on Stoic Habits", hits.single().title)
        assertTrue(LibrarySearch.search("#rice", videos, emptyList()).isEmpty())
    }

    @Test fun playlistsAreFound() {
        val p = Playlist("p1", "Morning stoics", "", listOf("aaaaaaaaaaa"), 0L)
        val kinds = LibrarySearch.search("stoic", videos, listOf(p)).map { it.kind }.toSet()
        assertTrue(HitKind.Playlist in kinds)
        assertTrue(HitKind.Video in kinds)
    }

    @Test fun anEmptyBoxFindsNothing() {
        assertTrue(LibrarySearch.search("   ", videos, emptyList()).isEmpty())
    }

    // The search box on every list now forgives skipped letters in a title, but not in long highlight text.
    @Test fun listFilterForgivesTitlesButNotLongText() {
        assertTrue(stoic.let { matchesQuery("mrcs", it.meta.title) })
        assertFalse(matchesQuery("pwr", "x".repeat(200) + " power over"))
        assertTrue(matchesQuery("power", "x".repeat(200) + " power over"))
    }
}

class HighlightTagTest {
    private val video = SavedVideo(VideoMeta("abc12345678", "A talk", "A speaker"))

    @Test fun tagsGoAfterTheNoteAsObsidianTags() {
        val h = Highlight("1", 83.0, 90.0, "words here", "see [[Memory palace]]", 0, tags = listOf("poem", "memorize"))
        val out = app.obsilearn.obsidian.NoteBuilder.highlightEntry(video, h, app.obsi.core.data.AppSettings())
        // The tags end the note line; the block id comes after, on its own line.
        assertTrue(out, out.endsWith("see [[Memory palace]] #poem #memorize\n\n^hl-1"))
    }

    @Test fun noTagsAddsNothing() {
        val h = Highlight("1", 83.0, 90.0, "words here", "", 0)
        val out = app.obsilearn.obsidian.NoteBuilder.highlightEntry(video, h, app.obsi.core.data.AppSettings())
        assertFalse(out.contains("#"))
    }

    @Test fun aTimedNoteKeepsItsTags() {
        val h = Highlight("1", 5.0, 5.0, "", "the drop", 0, tags = listOf("song"))
        val out = app.obsilearn.obsidian.NoteBuilder.highlightEntry(video, h, app.obsi.core.data.AppSettings())
        // The tags end the note; the block id ends the line.
        assertTrue(out, out.endsWith("the drop #song ^hl-1"))
    }

    @Test fun searchFindsAHighlightByItsTag() {
        val v = video.copy(highlights = listOf(Highlight("1", 83.0, 90.0, "words here", "", 0, tags = listOf("poem"))))
        val hits = LibrarySearch.search("#poem", listOf(v), emptyList())
        assertTrue(hits.any { it.kind == HitKind.Highlight && it.sec == 83.0 })
        assertTrue(LibrarySearch.search("poem", listOf(v), emptyList()).any { it.kind == HitKind.Highlight })
    }
}

/** Search ignores case, accents and apostrophes. */
class SearchFoldTest {
    private val v = SavedVideo(
        VideoMeta("fffffffffff", "Café Society", "Les Élèves"),
        highlights = listOf(Highlight("t1", 10.0, 12.0, "I don’t know where it went", "", 0)),
    )

    @Test fun dontFindsDont() {
        val hit = LibrarySearch.search("dont", listOf(v), emptyList()).first { it.kind == HitKind.Highlight }
        val r = hit.snippetMatch!!
        assertEquals("don’t", hit.snippet!!.substring(r.first, r.last + 1))
    }

    @Test fun cafeFindsCafeWithItsAccent() {
        assertTrue(LibrarySearch.search("cafe", listOf(v), emptyList()).any { it.kind == HitKind.Video })
        assertTrue(LibrarySearch.named("cafe", listOf(app.obsilearn.data.Named("c", "Café course")), HitKind.Course).isNotEmpty())
    }
}
