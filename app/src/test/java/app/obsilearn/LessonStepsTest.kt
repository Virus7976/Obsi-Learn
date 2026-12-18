package app.obsilearn

import app.obsi.core.data.Line
import app.obsilearn.data.LessonSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LessonStepsTest {
    private val ids = listOf("a", "b", "c")

    @Test fun nextAndPreviousInTheMiddle() {
        assertEquals("c", LessonSteps.step(ids, "b", 1) { it })
        assertEquals("a", LessonSteps.step(ids, "b", -1) { it })
    }

    @Test fun nothingPastEitherEnd() {
        assertNull(LessonSteps.step(ids, "a", -1) { it })
        assertNull(LessonSteps.step(ids, "c", 1) { it })
    }

    @Test fun anUnknownLessonHasNoNeighbours() {
        assertNull(LessonSteps.step(ids, "x", 1) { it })
        assertNull(LessonSteps.step(emptyList<String>(), "a", 1) { it })
    }

    @Test fun captionIsTheLineBeingSaid() {
        val lines = listOf(Line(0.0, 4.0, "one"), Line(5.0, 9.0, "two"), Line(20.0, 25.0, "three"))
        assertEquals("one", LessonSteps.captionAt(lines, 0.0))
        assertEquals("one", LessonSteps.captionAt(lines, 4.9))
        assertEquals("two", LessonSteps.captionAt(lines, 7.0))
        // It stays a moment after its end, then the pause is empty.
        assertEquals("two", LessonSteps.captionAt(lines, 10.0))
        assertNull(LessonSteps.captionAt(lines, 15.0))
        assertEquals("three", LessonSteps.captionAt(lines, 21.0))
    }

    @Test fun noCaptionBeforeTheFirstLineOrWithNoLines() {
        assertNull(LessonSteps.captionAt(listOf(Line(3.0, 5.0, "x")), 1.0))
        assertNull(LessonSteps.captionAt(emptyList(), 1.0))
    }

    @Test fun chapterToShowIsThePlayingOne() {
        assertEquals(2, LessonSteps.chapterToShow(2, 5))
        assertEquals(0, LessonSteps.chapterToShow(-1, 5))
        assertEquals(0, LessonSteps.chapterToShow(7, 5))
    }
}
