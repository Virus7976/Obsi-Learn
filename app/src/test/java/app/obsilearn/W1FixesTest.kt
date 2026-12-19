package app.obsilearn

import app.obsi.core.data.AppSettings
import app.obsi.core.data.Highlight
import app.obsilearn.data.Course
import app.obsilearn.data.Entry
import app.obsilearn.data.Feed
import app.obsilearn.data.FileCache
import app.obsilearn.data.Layout
import app.obsilearn.data.Lesson
import app.obsilearn.data.Module
import app.obsi.core.doc.PdfWords
import app.obsilearn.data.Resource
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.Source
import app.obsilearn.data.SourceErrors
import app.obsilearn.data.VideoMeta
import app.obsilearn.data.contentKey
import app.obsilearn.data.fraction
import app.obsilearn.data.placeLabel
import app.obsilearn.data.publishedDate
import app.obsilearn.data.sampleSize
import app.obsilearn.obsidian.NoteBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class W1FixesTest {
    private val file = VideoMeta("f1", "Notes", "Course", parent = "l1", file = "content://x/notes.pdf", ext = "pdf", words = 1000)
    private val lesson = VideoMeta("l1", "Intro", "Course", durationSec = 600)

    // ---- places: a file's place is a word, said as how far in ----

    @Test fun fileHighlightsSayHowFarIn() {
        assertEquals("40% in", placeLabel(file, 400.0))
        assertEquals("Start of the PDF", placeLabel(file, 3.0))
        assertEquals("PDF", placeLabel(file.copy(words = 0), 400.0))
        assertEquals("25:34", placeLabel(lesson, 1534.0))
    }

    @Test fun fileNoteUsesPlaceAndFileLink() {
        val h = Highlight(id = "h", startSec = 400.0, endSec = 410.0, text = "some words", w0 = 400, w1 = 410)
        val s = AppSettings(highlightFormat = "> {text} [{time}]({link})", highlightSyntax = "plain")
        val md = NoteBuilder.highlightEntry(SavedVideo(meta = file, highlights = listOf(h)), h, s)
        assertTrue(md, md.contains("[40% in ↗](obsilearn://file/f1?t=400)"))
        assertFalse(md, md.contains("6:40"))
        val lessonMd = NoteBuilder.highlightEntry(SavedVideo(meta = lesson, highlights = listOf(h)), h, s)
        assertTrue(lessonMd, lessonMd.contains("[6:40](obsilearn://lesson/l1?t=400)"))
    }

    @Test fun progressIsByWordsForFilesAndTimeForLessons() {
        assertEquals(0.5f, SavedVideo(meta = file, positionSec = 500.0).fraction(), 0.001f)
        assertEquals(0.25f, SavedVideo(meta = lesson, positionSec = 150.0).fraction(), 0.001f)
        assertEquals(0f, SavedVideo(meta = lesson.copy(durationSec = 0), positionSec = 150.0).fraction(), 0.001f)
    }

    @Test fun publishedDateIsADay() {
        assertEquals("", publishedDate(0))
        assertEquals("2025-11-13", publishedDate(1763031600000L))
    }

    // ---- search and review ignore the place you are at ----

    @Test fun contentKeyIgnoresThePlace() {
        val list = listOf(SavedVideo(meta = lesson, positionSec = 10.0))
        val moved = listOf(list[0].copy(positionSec = 99.0, playedAt = 5L))
        assertEquals(list.contentKey(), moved.contentKey())
        val marked = listOf(list[0].copy(highlights = listOf(Highlight(id = "a", startSec = 1.0, endSec = 2.0, text = "x"))))
        assertNotEquals(list.contentKey(), marked.contentKey())
    }

    // ---- away from home ----

    private val nas = Source("smb-1", "smb", "NAS", "smb://192.168.1.10/share")
    private val homeDav = Source("webdav-1", "webdav", "NAS", "http://192.168.1.10:5005/Courses")
    private val cloudDav = Source("webdav-2", "webdav", "Koofr", "https://app.koofr.net/dav/Koofr")
    private val drive = Source("gdrive-1", "gdrive", "Drive", "root")
    private val folder = Source("folder-1", "folder", "Phone", "content://tree/x")

    @Test fun homeServersAreKnown() {
        assertTrue(SourceErrors.isLan(nas))
        assertTrue(SourceErrors.isLan(homeDav))
        assertTrue(SourceErrors.isLan(Source("hub-1", "hub", "PC", "192.168.1.20:8787")))
        assertTrue(SourceErrors.isLan(Source("webdav-3", "webdav", "NAS", "http://nas.local:5005/x")))
        assertFalse(SourceErrors.isLan(cloudDav))
        assertFalse(SourceErrors.isLan(drive))
    }

    @Test fun awayFromTheServerIsSaid() {
        val refused = java.net.ConnectException("failed to connect")
        val offline = SourceErrors.Net(online = false, local = false)
        val mobile = SourceErrors.Net(online = true, local = false)
        val home = SourceErrors.Net(online = true, local = true)
        assertEquals(SourceErrors.AWAY, SourceErrors.awayWords(refused, offline, nas))
        assertEquals(SourceErrors.AWAY, SourceErrors.awayWords(refused, mobile, homeDav))
        assertEquals(SourceErrors.NO_INTERNET, SourceErrors.awayWords(refused, offline, drive))
        // At home the real reason is said; a file on the phone never needs the network.
        assertNull(SourceErrors.awayWords(refused, home, nas))
        assertNull(SourceErrors.awayWords(refused, offline, folder))
        // On mobile data a cloud server is reachable, so its own error stands.
        assertNull(SourceErrors.awayWords(refused, mobile, cloudDav))
        // Not a network failure: a wrong password is still a wrong password.
        assertNull(SourceErrors.awayWords(SecurityException("bad login"), mobile, nas))
    }

    @Test fun theRealReasonIsKept() {
        // No network check set (as in tests): a source's own words come through.
        SourceErrors.network = null
        assertEquals("Sign in with Google again: Sources, then Google Drive.",
            SourceErrors.say(app.obsilearn.data.SourceException("Sign in with Google again: Sources, then Google Drive."), drive))
        SourceErrors.network = { SourceErrors.Net(online = false, local = false) }
        try {
            assertEquals(SourceErrors.AWAY, SourceErrors.say(java.net.SocketTimeoutException(), nas))
        } finally { SourceErrors.network = null }
    }

    @Test fun refreshNamesWhatFailed() {
        assertNull(SourceErrors.refreshFailed(emptyList()))
        assertEquals("Could not read NAS. Too slow.", SourceErrors.refreshFailed(listOf("NAS" to "Too slow.")))
        assertEquals("Could not read NAS, Hub. Away.", SourceErrors.refreshFailed(listOf("NAS" to "Away.", "Hub" to "Away.")))
        assertEquals("Could not read NAS: Away. Drive: Sign in.", SourceErrors.refreshFailed(listOf("NAS" to "Away.", "Drive" to "Sign in.")))
    }

    // ---- podcasts keep their episode ids ----

    @Test fun feedGivesTheGuid() {
        val xml = """<rss><channel><title>Show</title>
<item><title>One</title><guid isPermaLink="false">ep-1</guid><enclosure url="https://cdn.example.com/a.mp3?ad=1" type="audio/mpeg"/></item>
<item><title>Two</title><enclosure url="https://cdn.example.com/b.mp3" type="audio/mpeg"/></item>
</channel></rss>"""
        val items = Feed.parse(xml).items
        assertEquals("ep-1", items[0].guid)
        assertEquals("", items[1].guid)
    }

    @Test fun oldEpisodesKeepTheirIdsAndNoneShowTwice() {
        val src = "feed-1"
        // Saved before ids came from the feed: the id is made from the audio address.
        val old = listOf(Lesson(Layout.id(src, "https://cdn/a.mp3"), "One", media = "https://cdn/a.mp3"))
        val fresh = listOf(
            Lesson(Layout.id(src, "ep-1"), "One", media = "https://cdn/a.mp3", guid = "ep-1"),
            Lesson(Layout.id(src, "ep-2"), "Two", media = "https://cdn/b.mp3", guid = "ep-2"),
        )
        val kept = Feed.keepIds(old, fresh)
        assertEquals(old[0].id, kept[0].id)
        assertEquals("ep-1", kept[0].guid)
        assertEquals(Layout.id(src, "ep-2"), kept[1].id)
        // Next time the audio address changes (a new ad): the guid still finds it.
        val moved = listOf(Lesson(Layout.id(src, "ep-1"), "One", media = "https://cdn/a2.mp3", guid = "ep-1"))
        assertEquals(old[0].id, Feed.keepIds(kept, moved)[0].id)
    }

    // ---- a course of only unnumbered PDFs ----

    @Test fun unnumberedPdfsBecomeReadingLessons() {
        val s = Source("folder-1", "folder", "Books", "content://tree/x")
        val files = listOf(Entry(listOf("Guide", "intro.pdf"), "u1"), Entry(listOf("Guide", "advanced.pdf"), "u2"))
        val c = Layout.courses(s, files).single()
        assertEquals(2, c.lessons.size)
        assertTrue(c.lessons.all { it.kind == "doc" && it.media.isBlank() && it.resources.size == 1 })
        assertTrue(c.modules.all { it.resources.isEmpty() })
    }

    @Test fun aCourseWithVideosKeepsLooseFilesAsModuleFiles() {
        val s = Source("folder-1", "folder", "C", "content://tree/x")
        val files = listOf(Entry(listOf("C", "01 Intro.mp4"), "v1"), Entry(listOf("C", "Extra", "cheatsheet.pdf"), "p1"))
        val c = Layout.courses(s, files).single()
        assertEquals(1, c.lessons.size)
        assertTrue(c.modules.any { it.resources.any { r -> r.uri == "p1" } })
    }

    // ---- module files belong to a lesson ----

    @Test fun moduleFilesAreHeldByALesson() {
        val m1 = Module("m1", "One", listOf(Lesson("a", "A", media = "v", resources = listOf(Resource("R", "r1", "pdf")))), listOf(Resource("Loose", "x1", "pdf")))
        val m2 = Module("m2", "Extras", emptyList(), listOf(Resource("Sheet", "x2", "pdf")))
        val c = Course("c", "s", "C", listOf(m1, m2))
        assertEquals("a", c.ownerOf(m1))
        assertEquals("a", c.ownerOf(m2))
        assertEquals(listOf("r1", "x1", "x2"), c.filesOf("a").map { it.first })
        assertEquals("a", Course("c", "s", "C", listOf(m2, m1)).ownerOf(m2))
        assertNull(Course("c", "s", "C", listOf(m2)).ownerOf(m2))
    }

    // ---- a word on the PDF's pages ----

    @Test fun aWordFindsItsPage() {
        val map = PdfWords.match(listOf("alpha", "beta", "gamma", "delta"), listOf("alpha beta", "gamma delta"))
        assertEquals(0, map.pageOf(1))
        assertEquals(1, map.pageOf(3))
        assertEquals(1, map.pageOf(99))
        assertEquals(0, PdfWords.pageByShare(0, 100, 10))
        assertEquals(4, PdfWords.pageByShare(45, 100, 10))
        assertEquals(9, PdfWords.pageByShare(100, 100, 10))
        assertEquals(0, PdfWords.pageByShare(5, 0, 10))
    }

    // ---- pictures are shrunk ----

    @Test fun bigPicturesAreHalved() {
        assertEquals(1, sampleSize(1000, 800, 2000))
        assertEquals(4, sampleSize(8000, 6000, 2000))
        assertEquals(2, sampleSize(4000, 3000, 2000))
        assertEquals(1, sampleSize(0, 0, 2000))
    }

    // ---- the cache of fetched files ----

    @Test fun cacheDropsTheOldestFirst() {
        val dir = java.nio.file.Files.createTempDirectory("cache").toFile()
        try {
            val a = java.io.File(dir, "a").apply { writeBytes(ByteArray(100)); setLastModified(1_000_000L) }
            val b = java.io.File(dir, "b").apply { writeBytes(ByteArray(100)); setLastModified(2_000_000L) }
            val c = java.io.File(dir, "c").apply { writeBytes(ByteArray(100)); setLastModified(3_000_000L) }
            FileCache.trim(dir, max = 200, keep = a)
            // a is kept because it was just fetched; b is the oldest of the rest.
            assertTrue(a.exists()); assertFalse(b.exists()); assertTrue(c.exists())
            val from = java.io.File(dir, "x.part").apply { writeText("hi") }
            val to = java.io.File(dir, "x").apply { writeText("old") }
            FileCache.move(from, to)
            assertEquals("hi", to.readText()); assertFalse(from.exists())
        } finally { dir.deleteRecursively() }
    }
}
