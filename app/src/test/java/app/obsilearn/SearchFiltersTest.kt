package app.obsilearn

import app.obsi.core.data.Highlight
import app.obsilearn.data.HitKind
import app.obsilearn.data.LibrarySearch
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.VideoMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The hidden filters typed in the library search: each narrows what the words find, and alone they list. */
class SearchFiltersTest {
    private val day = 86_400_000L
    private val now = System.currentTimeMillis()
    private val longNew = SavedVideo(
        VideoMeta("aaaaaaaaaaa", "Sleep and the brain", "Andrew Huberman", durationSec = 3600),
        tags = listOf("sleep"), addedAt = now - 2 * day,
        highlights = listOf(Highlight("h1", 60.0, 70.0, "Light in the morning sets the clock", "try it", 0)),
    )
    private val shortDone = SavedVideo(
        VideoMeta("bbbbbbbbbbb", "Sleep tips in five minutes", "Lex Fridman", durationSec = 300),
        doneAt = now - day, addedAt = now - 400 * day, pinned = true,
    )
    private val all = listOf(longNew, shortDone)
    private fun ids(q: String) = LibrarySearch.search(q, all, emptyList()).filter { it.kind == HitKind.Video }.map { it.videoId }

    @Test fun wordsAloneFindBoth() {
        assertEquals(setOf("aaaaaaaaaaa", "bbbbbbbbbbb"), ids("sleep").toSet())
    }

    @Test fun eachFilterNarrows() {
        assertEquals(listOf("aaaaaaaaaaa"), ids("sleep by:huberman"))
        assertEquals(listOf("aaaaaaaaaaa"), ids("sleep by:ah"))
        assertEquals(listOf("bbbbbbbbbbb"), ids("sleep is:done"))
        assertEquals(listOf("aaaaaaaaaaa"), ids("sleep is:new"))
        assertEquals(listOf("bbbbbbbbbbb"), ids("sleep is:pinned"))
        assertEquals(listOf("aaaaaaaaaaa"), ids("sleep has:highlights"))
        assertEquals(listOf("aaaaaaaaaaa"), ids("sleep tag:sleep"))
        assertEquals(listOf("aaaaaaaaaaa"), ids("sleep >20m"))
        assertEquals(listOf("bbbbbbbbbbb"), ids("sleep <10m"))
        assertEquals(listOf("aaaaaaaaaaa"), ids("sleep after:30d"))
        assertEquals(listOf("bbbbbbbbbbb"), ids("sleep before:30d"))
        assertEquals(listOf("aaaaaaaaaaa"), ids("sleep -tips"))
        assertEquals(listOf("bbbbbbbbbbb"), ids("sleep -is:new"))
    }

    @Test fun filtersAloneListWhatFits() {
        assertEquals(listOf("aaaaaaaaaaa"), ids("is:new"))
        assertEquals(listOf("bbbbbbbbbbb", "aaaaaaaaaaa"), ids(">1m")) // pinned first, then newest
        assertTrue(ids("by:nobody").isEmpty())
    }

    @Test fun inHighlightsListsHighlights() {
        val hits = LibrarySearch.search("in:highlights", all, emptyList())
        assertEquals(listOf(HitKind.Highlight), hits.map { it.kind }.distinct())
        assertEquals(60.0, hits.single().sec, 0.0)
        assertTrue(LibrarySearch.search("morning in:highlights", all, emptyList()).all { it.kind == HitKind.Highlight })
    }

    @Test fun aWordThatLooksLikeAFilterIsStillAWord() {
        assertTrue(LibrarySearch.search("ratio: 3:2", all, emptyList()).isEmpty())
    }
}
