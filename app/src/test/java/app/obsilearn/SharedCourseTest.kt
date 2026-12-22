package app.obsilearn

import app.obsilearn.data.SharedCourse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedCourseTest {
    private val fallback = "Shared 22 Dec"

    @Test fun theSharedPartOfTheNamesNamesTheCourse() {
        assertEquals("Photography Basics", SharedCourse.name(listOf("Photography Basics - 01 Light.mp4", "Photography Basics - 02 Shade.mp4"), fallback))
        assertEquals("Spanish A1", SharedCourse.name(listOf("Spanish_A1_Lesson_03.mp3", "Spanish_A1_Lesson_10.mp3", "Spanish_A1_Lesson_04.mp3"), fallback))
    }

    @Test fun namesThatShareOnlyANumberOrAWordLikeLessonGetTheFallback() {
        assertEquals(fallback, SharedCourse.name(listOf("01 Intro.mp4", "02 Setup.mp4"), fallback))
        assertEquals(fallback, SharedCourse.name(listOf("Lesson 1.mp4", "Lesson 2.mp4"), fallback))
        assertEquals(fallback, SharedCourse.name(listOf("VID_20241201_1.mp4", "VID_20241203_2.mp4"), fallback))
        assertEquals(fallback, SharedCourse.name(listOf("Intro.mp4", "Wrap up.mp4"), fallback))
        assertEquals(fallback, SharedCourse.name(listOf("WhatsApp Video 2024-12-01 at 10.00.01.mp4", "WhatsApp Video 2024-12-01 at 10.05.13.mp4"), fallback))
    }

    @Test fun oneFileHasNothingToShare() {
        assertEquals(fallback, SharedCourse.name(listOf("Photography Basics.mp4"), fallback))
        assertEquals(fallback, SharedCourse.name(emptyList(), fallback))
    }

    @Test fun filesAreOrderedTheWayAPersonCounts() {
        val names = listOf("10 Wrap up.mp4", "2 Light.mp4", "1 Intro.mp4")
        assertEquals(listOf("1 Intro.mp4", "2 Light.mp4", "10 Wrap up.mp4"), SharedCourse.ordered(names) { it })
    }

    @Test fun onlyVideoAndAudioPlay() {
        assertTrue(SharedCourse.playable("a.mp4", null))
        assertTrue(SharedCourse.playable("a.M4A", null))
        assertTrue(SharedCourse.playable("1000123", "video/mp4"))
        assertTrue(SharedCourse.playable("note", "audio/ogg"))
        assertFalse(SharedCourse.playable("slides.pdf", "application/pdf"))
        assertFalse(SharedCourse.playable("photo.jpg", "image/jpeg"))
    }
}
