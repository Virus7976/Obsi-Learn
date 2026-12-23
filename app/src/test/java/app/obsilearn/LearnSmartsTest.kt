package app.obsilearn

import app.obsilearn.data.CoursePace
import app.obsilearn.data.Lesson
import app.obsilearn.data.SaveAhead
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.TidySaves
import app.obsilearn.data.VideoMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnSmartsTest {
    private val day = 24L * 60 * 60 * 1000
    private fun lesson(id: String, sec: Int = 0, media: String = "m/$id.mp4") = Lesson(id, "Lesson $id", media = media, duration = sec)
    private fun saved(id: String, doneAt: Long = 0L, playedAt: Long = 0L) =
        SavedVideo(VideoMeta(id, "Lesson $id", "Course"), doneAt = doneAt, playedAt = playedAt)

    @Test fun timeLeftTakesOffWhatIsDoneAndHeard() {
        val ls = listOf(lesson("a", 600), lesson("b", 600), lesson("c", 1200))
        val left = CoursePace.left(ls, 1f, { it.duration }, { if (it.id == "b") 300.0 else 0.0 }, { it.id == "a" })!!
        assertEquals(1500L, left.seconds)
        assertEquals(2, left.lessons)
        assertTrue(left.exact)
        assertEquals("25 min left", CoursePace.leftWords(left, 1f))
    }

    @Test fun speedShortensTheTimeAndIsSaid() {
        val ls = listOf(lesson("a", 3600), lesson("b", 3600))
        val left = CoursePace.left(ls, 2f, { it.duration }, { 0.0 }, { false })!!
        assertEquals(3600L, left.seconds)
        assertEquals("1 h left at 2x", CoursePace.leftWords(left, 2f))
    }

    @Test fun unknownLengthsAreGuessedAndSaidAbout() {
        val ls = listOf(lesson("a", 600), lesson("b", 0), lesson("c", 1200))
        val left = CoursePace.left(ls, 1f, { it.duration }, { 0.0 }, { false })!!
        assertEquals(2700L, left.seconds)
        assertFalse(left.exact)
        assertTrue(CoursePace.leftWords(left, 1f).startsWith("about "))
    }

    @Test fun tooLittleKnownGivesNoTime() {
        val ls = listOf(lesson("a", 600), lesson("b"), lesson("c"), lesson("d"))
        assertNull(CoursePace.left(ls, 1f, { it.duration }, { 0.0 }, { false }))
        // Nothing left: nothing to say.
        assertNull(CoursePace.left(ls.take(1), 1f, { it.duration }, { 0.0 }, { true }))
        // Reading lessons have no time.
        assertNull(CoursePace.left(listOf(lesson("r", 0, media = "")), 1f, { it.duration }, { 0.0 }, { false }))
    }

    @Test fun heardPastTheEndNeverGoesBelowZero() {
        val left = CoursePace.left(listOf(lesson("a", 100)), 1f, { it.duration }, { 500.0 }, { false })!!
        assertEquals(0L, left.seconds)
    }

    @Test fun durationWords() {
        assertEquals("under a minute", CoursePace.words(20))
        assertEquals("1 min", CoursePace.words(60))
        assertEquals("45 min", CoursePace.words(45 * 60))
        assertEquals("2 h", CoursePace.words(2 * 3600))
        assertEquals("3 h 20 min", CoursePace.words(3 * 3600 + 20 * 60))
    }

    @Test fun paceNeedsThreeRecentFinishes() {
        val now = 100 * day
        assertNull(CoursePace.finishBy(listOf(now - day, now - 2 * day), 10, now))
        // Old finishes do not count.
        assertNull(CoursePace.finishBy(listOf(now - 40 * day, now - 41 * day, now - 42 * day), 10, now))
        assertNull(CoursePace.finishBy(listOf(now - day, now - 2 * day, now - 3 * day), 0, now))
    }

    @Test fun paceIsNeverFasterThanAWeeksWorth() {
        val now = 100 * day
        // Seven lessons in one evening reads as one a day, not seven.
        val by = CoursePace.finishBy(List(7) { now - it * 60_000L }, 7, now)!!
        assertEquals(now + 7 * day, by)
        // Fourteen over two weeks is one a day too.
        val steady = CoursePace.finishBy(List(14) { now - (it + 1) * day }, 3, now)!!
        assertEquals(now + 3 * day, steady)
    }

    @Test fun aWholeModuleMarkedDoneIsOneTapNotAPace() {
        val now = 100 * day
        // Twenty lessons stamped in the same second count once: not enough for a pace on their own.
        assertNull(CoursePace.finishBy(List(20) { now - day + it }, 10, now))
        // With two real finishes beside them, the module is one more, not twenty.
        val by = CoursePace.finishBy(List(20) { now - day + it } + listOf(now - 3 * day, now - 5 * day), 3, now)!!
        assertEquals(now + 7 * day, by)
    }

    @Test fun overAYearIsNotGuessed() {
        val now = 100 * day
        assertNull(CoursePace.finishBy(listOf(now - day, now - 10 * day, now - 20 * day), 500, now))
    }

    @Test fun saveAheadTakesTheNextTwoThatPlay() {
        val ls = listOf(lesson("a"), lesson("b"), lesson("r", media = ""), lesson("c"), lesson("d"), lesson("e"))
        assertEquals(listOf("b", "c"), SaveAhead.pick(ls, "a", { false }, { false }))
        // Done lessons are skipped; saved ones keep their place in the two, so it never runs far ahead.
        assertEquals(listOf("d"), SaveAhead.pick(ls, "a", { it == "b" }, { it == "c" }))
        assertEquals(emptyList<String>(), SaveAhead.pick(ls, "e", { false }, { false }))
        assertEquals(emptyList<String>(), SaveAhead.pick(ls, "zz", { false }, { false }))
    }

    @Test fun tidyTakesOnlyLessonsDoneAndUnplayedForAWeek() {
        val now = 100 * day
        val byId = listOf(
            saved("old", doneAt = now - 10 * day, playedAt = now - 10 * day),
            saved("recent", doneAt = now - 2 * day, playedAt = now - 2 * day),
            saved("replayed", doneAt = now - 10 * day, playedAt = now - day),
            saved("notdone", playedAt = now - 30 * day),
            saved("queued", doneAt = now - 10 * day, playedAt = now - 10 * day),
        ).associateBy { it.meta.id }
        val due = TidySaves.due(listOf("old", "recent", "replayed", "notdone", "queued", "unknown"), byId, setOf("queued"), now)
        assertEquals(listOf("old"), due)
    }

    @Test fun tidySaysWhatItFreed() {
        assertEquals("Cleared 1 watched lesson", TidySaves.said(1, 0.4))
        assertNotNull(TidySaves.said(3, 420.0).takeIf { it.startsWith("Cleared 3 watched lessons, ") && it.endsWith(" MB") })
        assertTrue(TidySaves.said(5, 2048.0).endsWith(" GB"))
    }
}
