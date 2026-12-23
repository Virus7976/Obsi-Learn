package app.obsilearn

import app.obsi.core.data.Cue
import app.obsi.core.data.Highlight
import app.obsi.core.export.ExportDoc
import app.obsi.core.export.ObsiFile
import app.obsilearn.data.Course
import app.obsilearn.data.ExportParts
import app.obsilearn.data.Lesson
import app.obsilearn.data.Module
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.VideoMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ExportPartsTest {
    private fun lesson(id: String, title: String, media: String = "", file: String = "", kind: String = "video") =
        Lesson(id = id, title = title, media = media, file = file, kind = kind)

    private fun saved(id: String, title: String, vararg marks: Highlight, done: Boolean = false) =
        SavedVideo(meta = VideoMeta(id = id, title = title, author = "Course"), highlights = marks.toList(), doneAt = if (done) 1L else 0L)

    private fun mark(id: String, at: Double, text: String, note: String = "", color: Int = 0) =
        Highlight(id = id, startSec = at, endSec = at + 4, text = text, note = note, color = color)

    // ---- endings and names

    @Test fun endingFromTheFileNameFirst() {
        assertEquals("mkv", ExportParts.mediaExt(lesson("a", "A", media = "https://x.test/v?id=1", file = "Intro.mkv")))
    }

    @Test fun endingFromAnAddressWithAQuery() {
        assertEquals("mp3", ExportParts.mediaExt(lesson("a", "A", media = "https://feed.test/ep/12.mp3?source=rss", kind = "audio")))
    }

    @Test fun endingFromAPhoneFolderAddress() {
        assertEquals("mp4", ExportParts.mediaExt(lesson("a", "A", media = "content://com.android.externalstorage.documents/tree/primary%3AC/document/primary%3AC%2FLesson%201.mp4")))
    }

    @Test fun endingFallsBackOnTheKind() {
        assertEquals("mp4", ExportParts.mediaExt(lesson("a", "A", media = "https://hub.test/stream/42")))
        assertEquals("mp3", ExportParts.mediaExt(lesson("a", "A", media = "https://hub.test/stream/42", kind = "audio")))
    }

    @Test fun soundTakenFromAVideoIsM4a() {
        val l = lesson("a", "A", file = "x.mp4")
        assertEquals("m4a", ExportParts.savedExt(l, "audio"))
        assertEquals("mp4", ExportParts.savedExt(l, "video"))
    }

    @Test fun rowNames() {
        assertEquals("Video (MP4)", ExportParts.mediaLabel("video", "mp4", episode = false))
        assertEquals("Audio (MP3)", ExportParts.mediaLabel("audio", "mp3", episode = false))
        assertEquals("Audio (M4A)", ExportParts.mediaLabel("video", "m4a", episode = false))
        assertEquals("Episode audio (MP3)", ExportParts.mediaLabel("audio", "mp3", episode = true))
    }

    @Test fun onlyMp4FamilySoundIsKeptAsM4a() {
        assertTrue(ExportParts.soundAsM4a("mp4"))
        assertTrue(ExportParts.soundAsM4a("MOV"))
        assertFalse(ExportParts.soundAsM4a("mkv"))
        assertFalse(ExportParts.soundAsM4a("webm"))
    }

    // ---- captions and documents

    @Test fun captionsFromCuesNeverOverlap() {
        val lines = ExportParts.captionLines(listOf(Cue(0.0, 5.0, "One"), Cue(3.0, 2.0, "Two"), Cue(9.0, 0.0, " "), Cue(10.0, 0.0, "Three")))
        assertEquals(listOf("One", "Two", "Three"), lines.map { it.text })
        assertEquals(3.0, lines[0].end, 0.0001)
        assertTrue(lines[2].end > lines[2].start)
    }

    @Test fun lessonNoteMarksHighlightsInTheTranscriptWithTimes() {
        val v = saved("l1", "First steps", mark("h1", 2.0, "the quick fox", note = "remember"))
        val lines = ExportParts.captionLines(listOf(Cue(0.0, 3.0, "Here is the quick fox."), Cue(3.0, 3.0, "It jumps.")))
        val md = ExportParts.lessonDoc(v, "Course", "Basics", lesson("l1", "First steps"), lines).markdown()
        assertTrue(md, md.contains("==the quick fox=="))
        assertTrue(md, md.contains("obsilearn://lesson/l1?t=0"))
        assertTrue(md, md.contains("module: "))
        assertTrue(md, md.contains("remember"))
    }

    @Test fun aFilesHighlightsShowWhereTheyAreNotATime() {
        val meta = VideoMeta(id = "f1", title = "Slides", author = "Course", parent = "l1", file = "content://x/slides.pdf", ext = "pdf", words = 200)
        val v = SavedVideo(meta = meta, highlights = listOf(mark("h1", 100.0, "half way")))
        val doc = ExportParts.lessonDoc(v, "Course", "", null, emptyList())
        assertTrue(doc.blocks.isEmpty())
        assertEquals("50% in", doc.highlights.single().place)
        assertNull(doc.highlights.single().at)
    }

    @Test fun courseNotesGoByModuleAndLesson() {
        val course = Course(
            "c", "s", "Course", listOf(
                Module("m1", "Basics", listOf(lesson("a", "Alpha"), lesson("b", "Beta"))),
                Module("m2", "More", listOf(lesson("c", "Gamma"))),
            ),
        )
        val items = listOf(saved("a", "Alpha", mark("h1", 1.0, "first")), saved("b", "Beta"), saved("c", "Gamma", mark("h2", 5.0, "second", note = "why"))).associateBy { it.meta.id }
        val doc = ExportParts.courseDoc(course, items)
        val heads = doc.blocks.filterIsInstance<ExportDoc.Block.Heading>().map { it.text to it.level }
        assertEquals(listOf("Basics" to 2, "Alpha" to 3, "More" to 2, "Gamma" to 3), heads)
        assertTrue(doc.markdown().contains("==second=="))
        assertEquals("2", doc.properties["highlights"])
    }

    @Test fun courseNotesAreEmptyWithNothingHighlighted() {
        val course = Course("c", "s", "Course", listOf(Module("m1", "Basics", listOf(lesson("a", "Alpha")))))
        assertTrue(ExportParts.courseDoc(course, mapOf("a" to saved("a", "Alpha"))).blocks.isEmpty())
    }

    // ---- the course zip

    @Test fun lessonPathsAreNumberedInModuleFolders() {
        val course = Course(
            "c", "s", "Course", listOf(
                Module("m1", "Part 1.5: Setup", listOf(lesson("a", "Alpha"), lesson("b", "Beta/Gamma"))),
                Module("m2", "More", listOf(lesson("c", "Gamma"))),
            ),
        )
        val p = ExportParts.lessonPaths(course)
        assertTrue(p["a"]!!, p["a"]!!.startsWith("01 Part 1-5"))
        assertTrue(p["a"]!!.endsWith("/01 Alpha"))
        assertFalse(p["b"]!!.substringAfter('/').contains('/'))
        assertTrue(p["c"]!!.startsWith("02 More/01 "))
        assertEquals(p["a"]!!.substringBefore('/') + "/", ExportParts.moduleFolder(course, course.modules[0]))
    }

    @Test fun oneModuleHasNoFolders() {
        val course = Course("c", "s", "Course", listOf(Module("m1", "Lessons", (1..12).map { lesson("l$it", "Lesson $it") })))
        val p = ExportParts.lessonPaths(course)
        assertEquals("01 Lesson 1", p["l1"])
        assertEquals("12 Lesson 12", p["l12"])
        assertEquals("", ExportParts.moduleFolder(course, course.modules[0]))
    }

    @Test fun indexTicksDoneLessonsAndLinksTheirFiles() {
        val course = Course("c", "s", "My \"Course\"", listOf(Module("m1", "Lessons", listOf(lesson("a", "Alpha"), lesson("b", "Beta")))))
        val items = mapOf("a" to saved("a", "Alpha", mark("h", 1.0, "x"), done = true))
        val md = ExportParts.indexMd(course, items, mapOf("a" to listOf(ExportParts.Link("Video", "01 Alpha (1).mp4"))), now = 0L)
        assertTrue(md, md.contains("- [x] Alpha · 1 highlight · [Video](01%20Alpha%20%281%29.mp4)"))
        assertTrue(md, md.contains("- [ ] Beta"))
        assertTrue(md, md.contains("title: \"My \\\"Course\\\"\""))
        assertTrue(md, md.contains("2 lessons. 1 done."))
    }

    // ---- the .obsi file

    @Test fun obsiFileRoundTripAddsOnlyNewHighlights() {
        val mine = saved("l1", "Alpha", mark("h1", 1.0, "kept")).copy(goneHighlights = mapOf("h2" to 5L), tags = listOf("design"))
        val theirs = saved("l1", "Alpha", mark("h1", 1.0, "kept"), mark("h2", 8.0, "sent again")).copy(positionSec = 42.0, tags = listOf("Design", "type"))
        val item = ExportParts.obsiItem(theirs, "Course", "Basics", "video", publicMedia = "")
        val bytes = ByteArrayOutputStream().also { ObsiFile.write(it, item) }.toByteArray()
        val back = ObsiFile.read(ByteArrayInputStream(bytes))
        assertNotNull(back)
        val read = back!!.item
        assertEquals("obsilearn", read.app)
        assertEquals("lesson", read.kind)
        assertEquals(42.0, ExportParts.openAt(read), 0.0001)
        assertEquals("Course", ExportParts.extra(read, "course"))
        val merged = ExportParts.withImported(mine, read)
        assertEquals(listOf("h1", "h2"), merged.highlights.map { it.id })
        assertFalse("h2" in merged.goneHighlights)
        assertEquals(listOf("design", "type"), merged.tags)
    }

    @Test fun obsiFileKeepsHomeServersPrivate() {
        val v = saved("l1", "Alpha")
        val item = ExportParts.obsiItem(v, "Course", "", "video", publicMedia = "")
        assertEquals("obsilearn://lesson/l1", item.url)
        assertEquals("", ExportParts.extra(item, "media"))
        val shared = ExportParts.obsiItem(v, "Show", "", "audio", publicMedia = "https://feed.test/1.mp3")
        assertEquals("https://feed.test/1.mp3", ExportParts.extra(shared, "media"))
    }

    @Test fun findsTheLessonByIdThenByTitleInTheSameCourse() {
        val courses = listOf(
            Course("c1", "s", "Course", listOf(Module("m", "M", listOf(lesson("x1", "Alpha"), lesson("x2", "Beta"))))),
            Course("c2", "s", "Other", listOf(Module("m", "M", listOf(lesson("y1", "Alpha"))))),
        )
        fun item(id: String, title: String, course: String) = ExportParts.obsiItem(saved(id, title), course, "", "video", "")
        assertEquals("x2", ExportParts.findLesson(courses, item("x2", "Nope", "")))
        assertEquals("x1", ExportParts.findLesson(courses, item("zz", "alpha", "Course")))
        // Two lessons called Alpha with no course to tell them apart: none is guessed.
        assertNull(ExportParts.findLesson(courses, item("zz", "Alpha", "")))
        assertNull(ExportParts.findLesson(courses, item("zz", "Missing", "Course")))
    }

    @Test fun aCourseZipThatMissedSomeSaysWhat() {
        assertNull(ExportParts.partialNote(42, 0, 0))
        assertEquals("Saved 41 of 42 lessons. 1 could not be fetched.", ExportParts.partialNote(42, 1, 0))
        assertEquals("Saved 0 of 1 lesson. 1 could not be fetched.", ExportParts.partialNote(1, 1, 0))
        assertEquals("Saved 8 of 10 episodes. 2 could not be fetched.", ExportParts.partialNote(10, 2, 0, podcast = true))
        assertEquals("Saved 40 of 42 lessons. 2 lessons and 1 file could not be fetched.", ExportParts.partialNote(42, 2, 1))
        assertEquals("Saved every lesson. 3 files could not be fetched.", ExportParts.partialNote(42, 0, 3))
        assertEquals("Saved. 1 file could not be fetched.", ExportParts.partialNote(0, 0, 1))
    }

    @Test fun aHighlightsClipIsPaddedAndKeptInTheLesson() {
        assertEquals(9.5 to 21.5, ExportParts.clipTimes(10.0, 21.0))
        // A one-word highlight still makes a clip of over a second.
        assertEquals(0.0 to 1.5, ExportParts.clipTimes(0.0, 0.0))
        // Near the end of a 60-second lesson: it stops at the end.
        assertEquals(58.5 to 60.0, ExportParts.clipTimes(59.0, 59.8, durationSec = 60))
    }
}
