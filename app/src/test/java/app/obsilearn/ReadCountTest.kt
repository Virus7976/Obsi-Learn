package app.obsilearn

import app.obsilearn.data.ReadCounter
import app.obsilearn.data.readTimes
import app.obsilearn.data.readWhen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadCountTest {
    @Test fun readingToTheEndCountsOnce() {
        val c = ReadCounter()
        assertFalse(c.at(0.0)); assertFalse(c.at(0.5))
        assertTrue(c.at(0.98))
        // Moving a little at the end is the same read.
        assertFalse(c.at(0.95)); assertFalse(c.at(1.0))
    }

    @Test fun openingAFinishedFileAtItsEndDoesNotCount() {
        val c = ReadCounter()
        assertFalse(c.at(1.0)); assertFalse(c.at(0.99))
    }

    @Test fun readingItAgainFromTheTopCountsAgain() {
        val c = ReadCounter()
        assertTrue(c.at(0.2).not() && c.at(1.0))
        assertFalse(c.at(0.1))
        assertTrue(c.at(0.99))
    }

    @Test fun aShortFileOpenedAtItsStartCountsAtOnce() {
        assertTrue(ReadCounter(start = 0.0).at(1.0))
        assertFalse(ReadCounter(start = 1.0).at(1.0))
    }

    @Test fun words() {
        val day = 86_400_000L
        val now = 1_800_000_000_000L
        assertEquals("", readWhen(0, now))
        assertEquals("Today", readWhen(now - 1000, now))
        assertEquals("3 days ago", readWhen(now - 3 * day, now))
        assertEquals("", readTimes(0)); assertEquals("Read once", readTimes(1)); assertEquals("Read 4 times", readTimes(4))
    }
}
