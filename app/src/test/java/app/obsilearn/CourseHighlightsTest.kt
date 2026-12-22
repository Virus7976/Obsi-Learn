package app.obsilearn

import app.obsilearn.data.CourseHighlights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CourseHighlightsTest {
    private val order = CourseHighlights.order(listOf("intro", "light", "shade"))

    @Test fun lessonsKeepTheCourseOrder() {
        assertEquals(0, CourseHighlights.placeOf(order, "intro", ""))
        assertEquals(2, CourseHighlights.placeOf(order, "shade", ""))
    }

    @Test fun aFileBelongsToItsLesson() {
        assertEquals(1, CourseHighlights.placeOf(order, "light-slides.pdf", "light"))
    }

    @Test fun somethingFromAnotherCourseIsLeftOut() {
        assertNull(CourseHighlights.placeOf(order, "other", ""))
        assertNull(CourseHighlights.placeOf(order, "other.pdf", "elsewhere"))
    }

    @Test fun aBlankParentIsNotALesson() {
        val withBlank = CourseHighlights.order(listOf("", "a"))
        assertNull(CourseHighlights.placeOf(withBlank, "x", ""))
    }

    @Test fun aLessonListedTwiceKeepsItsFirstPlace() {
        assertEquals(0, CourseHighlights.order(listOf("a", "b", "a"))["a"])
    }

    @Test fun countWords() {
        assertEquals("No highlights", CourseHighlights.count(0))
        assertEquals("1 highlight", CourseHighlights.count(1))
        assertEquals("12 highlights", CourseHighlights.count(12))
    }
}
