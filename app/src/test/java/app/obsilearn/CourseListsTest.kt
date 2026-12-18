package app.obsilearn

import app.obsilearn.data.Course
import app.obsilearn.data.CourseLists
import app.obsilearn.data.Entry
import app.obsilearn.data.Layout
import app.obsilearn.data.Lesson
import app.obsilearn.data.Module
import app.obsilearn.data.ProgressNotes
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.Source
import app.obsilearn.data.VideoMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Done and not done between phones: the newer change wins, both ways. */
class DoneSyncTest {
    private val src = Source("s1", "folder", "C", "tree")
    private val course = Layout.courses(src, listOf(
        Entry(listOf("M1", "1. Intro.mp4"), "a"), Entry(listOf("M1", "2. Next.mp4"), "b"),
    )).single()
    private val l = course.lessons
    private fun v(id: String, doneAt: Long = 0, changed: Long = 0) =
        SavedVideo(VideoMeta(id, "t", "C"), doneAt = doneAt, doneChangedAt = changed)

    @Test fun notDoneOnAnotherPhoneComesHere() {
        // The other phone unticked it at 300; here it was done at 100.
        val note = ProgressNotes.render(course, mapOf(l[0].id to v(l[0].id, changed = 300)), "", 0)
        val m = ProgressNotes.merge(ProgressNotes.parse(note), mapOf(l[0].id to v(l[0].id, doneAt = 100)))
        assertFalse(m.getValue(l[0].id).done)
        assertEquals(300L, m.getValue(l[0].id).changed)
    }

    @Test fun aNoteBehindAChangeHereDoesNotUndoIt() {
        // Done at 100 in the note; this phone unticked it at 200, before the note was written again.
        val note = ProgressNotes.render(course, mapOf(l[0].id to v(l[0].id, doneAt = 100)), "", 0)
        val m = ProgressNotes.merge(ProgressNotes.parse(note), mapOf(l[0].id to v(l[0].id, changed = 200)))
        assertFalse(l[0].id in m)
    }

    @Test fun untickedByHandInObsidianCounts() {
        val here = mapOf(l[0].id to v(l[0].id, doneAt = 100))
        val note = ProgressNotes.render(course, here, "", 0).replace("- [x]", "- [ ]")
        val m = ProgressNotes.merge(ProgressNotes.parse(note), here, now = 999)
        assertFalse(m.getValue(l[0].id).done)
        assertEquals(999L, m.getValue(l[0].id).changed)
    }

    @Test fun tickedByHandInObsidianCounts() {
        val here = mapOf(l[1].id to v(l[1].id, changed = 50))
        val note = ProgressNotes.render(course, here, "", 0).replace("- [ ] [Next]", "- [x] [Next]")
        assertTrue(ProgressNotes.merge(ProgressNotes.parse(note), here).getValue(l[1].id).done)
    }

    @Test fun theNoteKeepsWhenDoneLastChanged() {
        val note = ProgressNotes.render(course, mapOf(l[0].id to v(l[0].id, doneAt = 100, changed = 150)), "", 0)
        assertEquals(150L, ProgressNotes.parse(note).getValue(l[0].id).changed)
        assertEquals(course.id, ProgressNotes.idOf(note))
    }
}

class CourseListsTest {
    private fun c(id: String, title: String = id, folder: String = "", order: Int = 0) = Course(id, "s", title, order = order, folder = folder)
    private fun lessons(n: Int) = (1..n).map { Lesson("l$it", "Lesson $it") }

    @Test fun foldersInsideFolders() {
        val all = listOf(c("a", folder = "Design"), c("b", folder = "Design/Type"), c("c"), c("d", folder = "Code/Web/"))
        val (top, here) = CourseLists.at(all, "")
        assertEquals(listOf("Code", "Design"), top)
        assertEquals(listOf("c"), here.map { it.id })
        val (inDesign, designCourses) = CourseLists.at(all, "Design")
        assertEquals(listOf("Design/Type"), inDesign)
        assertEquals(listOf("a"), designCourses.map { it.id })
        assertEquals(listOf("a", "b"), CourseLists.under(all, "Design").map { it.id })
        assertEquals(listOf("Code", "Code/Web", "Design", "Design/Type"), CourseLists.allFolders(all))
        assertEquals("Design", CourseLists.parent("Design/Type"))
        assertEquals("Type", CourseLists.name("Design/Type"))
        assertEquals("A/B", CourseLists.clean(" /A/ /B / "))
    }

    @Test fun sortsAndPutsFinishedLast() {
        val all = listOf(c("b", "Beta", order = 1), c("a", "Alpha", order = 2), c("z", "Zed", order = 3))
        val played = mapOf("a" to 10L, "b" to 30L, "z" to 50L)
        val frac = mapOf("a" to 0.5f, "b" to 0.9f, "z" to 1f)
        fun sort(mode: String) = CourseLists.sort(all, mode, { played[it.id]!! }, { frac[it.id]!! }, { frac[it.id] == 1f }).map { it.id }
        assertEquals(listOf("b", "a", "z"), sort(CourseLists.RECENT))
        assertEquals(listOf("a", "b", "z"), sort(CourseLists.TITLE))
        assertEquals(listOf("b", "a", "z"), sort(CourseLists.PROGRESS))
    }

    @Test fun nextIsAfterTheLastOneYouFinished() {
        val ls = lessons(5)
        // Peeked at lesson 2 long ago, then watched 3 and 4 to the end.
        val played = mapOf("l2" to 10L, "l3" to 20L, "l4" to 30L)
        val done = setOf("l1", "l3", "l4")
        assertEquals("l5", CourseLists.next(ls, { played[it] ?: 0 }, { it in done })?.id)
        // The one you played last is not done: go on with it.
        assertEquals("l2", CourseLists.next(ls, { if (it == "l2") 40 else played[it] ?: 0 }, { it in done })?.id)
        // Nothing played: the first not done. Everything done: nothing.
        assertEquals("l2", CourseLists.next(ls, { 0 }, { it in done })?.id)
        assertNull(CourseLists.next(ls, { 0 }, { true }))
        // Done to the end, one left before: that one.
        assertEquals("l2", CourseLists.next(ls, { if (it == "l5") 50 else 0 }, { it != "l2" })?.id)
    }

    @Test fun playsByItselfSkipsWhatIsDone() {
        val ls = lessons(4)
        assertEquals("l4", CourseLists.nextNotDone(ls, "l1") { it in setOf("l2", "l3") }?.id)
        assertNull(CourseLists.nextNotDone(ls, "l4") { false })
    }

    @Test fun selectUpToHere() {
        val ls = lessons(5)
        assertEquals(setOf("l1", "l2", "l3"), CourseLists.upTo(ls, setOf("l3")))
        assertEquals(setOf("l1", "l2", "l3", "l4"), CourseLists.upTo(ls, setOf("l2", "l4")))
    }

    @Test fun twoCoursesWithOneNameGetTwoNotes() {
        val names = ProgressNotes.names(listOf(Course("abcdef12", "s", "Part 1"), Course("99887766", "s", "Part 1"), Course("x", "s", "Other")))
        assertEquals("Part 1 abcdef", names["abcdef12"])
        assertEquals("Part 1 998877", names["99887766"])
        assertEquals("Other", names["x"])
    }

    @Suppress("unused") private val unusedModule = Module("m", "M")
}
