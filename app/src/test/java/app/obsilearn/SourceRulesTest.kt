package app.obsilearn

import app.obsilearn.data.HitKind
import app.obsilearn.data.LibrarySearch
import app.obsilearn.data.Named
import app.obsilearn.data.Source
import app.obsilearn.data.SourceErrors
import app.obsilearn.data.SourceRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceRulesTest {
    private fun src(id: String, kind: String, uri: String) = Source(id, kind, id, uri)

    @Test fun theSamePlaceTypedTwiceIsADuplicate() {
        val had = listOf(src("a", "webdav", "https://NAS.local:5006/Courses/"), src("b", "folder", "content://x/tree/1"))
        assertEquals("a", SourceRules.duplicateOf(had, src("n", "webdav", "http://nas.local:5006/Courses"))?.id)
        assertEquals("b", SourceRules.duplicateOf(had, src("n", "folder", "content://x/tree/1"))?.id)
        // Another folder on the same server, another kind, or pasted links are not the same.
        assertNull(SourceRules.duplicateOf(had, src("n", "webdav", "https://nas.local:5006/Other")))
        assertNull(SourceRules.duplicateOf(had, src("n", "smb", "nas.local:5006/Courses")))
        assertNull(SourceRules.duplicateOf(listOf(src("l", "links", "https://a/b.mp4")), src("n", "links", "https://a/b.mp4")))
    }

    @Test fun theBackCatalogueOfANewShowIsNotNew() {
        val day = 24 * 60 * 60 * 1000L
        val followed = 100 * day
        assertTrue(SourceRules.isNewEpisode(published = 101 * day, followedAt = followed, unplayed = true))
        assertFalse(SourceRules.isNewEpisode(published = 50 * day, followedAt = followed, unplayed = true))
        assertFalse(SourceRules.isNewEpisode(published = 101 * day, followedAt = followed, unplayed = false))
        // A feed that is a few hours late still counts; one with no dates counts as new when unplayed.
        assertTrue(SourceRules.isNewEpisode(published = followed - day / 2, followedAt = followed, unplayed = true))
        assertTrue(SourceRules.isNewEpisode(published = 0L, followedAt = followed, unplayed = true))
    }

    @Test fun onlyOldReachableSourcesAreReadAgainQuietly() {
        val now = 1_000_000_000L
        val old = now - SourceRules.STALE_MS - 1
        val sources = listOf(
            src("phone", "folder", "content://x"),
            src("nas", "smb", "smb://192.168.1.5/c"),
            src("feed", "feed", "https://example.com/feed"),
            src("fresh", "feed", "https://example.com/f2"),
            src("links", "links", "https://a/b.mp4"),
        )
        val read = mapOf("phone" to old, "nas" to old, "feed" to old, "fresh" to now - 1000L, "links" to 0L)
        fun stale(net: SourceErrors.Net?) = SourceRules.stale(sources, { read.getValue(it.id) }, now, net).map { it.id }
        assertEquals(listOf("phone", "nas", "feed"), stale(SourceErrors.Net(online = true, local = true)))
        assertEquals(listOf("phone", "feed"), stale(SourceErrors.Net(online = true, local = false)))
        assertEquals(listOf("phone"), stale(SourceErrors.Net(online = false, local = false)))
    }

    @Test fun coursesAndFilesAreFoundByName() {
        val courses = listOf(Named("c1", "Stoic Habits"), Named("c2", "Bass Guitar Basics"))
        val hits = LibrarySearch.named("stoic hab", courses, HitKind.Course)
        assertEquals(listOf("c1"), hits.map { it.videoId })
        assertEquals(HitKind.Course, hits.single().kind)
        val files = listOf(Named("l1", "Workbook", ref = "content://w.pdf", ext = "pdf"))
        val f = LibrarySearch.named("wrkbk", files, HitKind.File).single()
        assertEquals("content://w.pdf", f.ref)
        assertEquals("pdf", f.ext)
        assertTrue(LibrarySearch.named("#tag", files, HitKind.File).isEmpty())
    }
}
