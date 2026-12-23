package app.obsilearn

import app.obsi.core.data.Chapter
import app.obsi.core.data.Highlight
import app.obsilearn.data.CourseJump
import app.obsilearn.data.Feed
import app.obsilearn.data.LearnGoal
import app.obsilearn.data.NoteTime
import app.obsilearn.data.PodcastSmarts
import app.obsilearn.data.ShowTrim
import app.obsilearn.data.StudySheet
import app.obsilearn.ui.QueueDragMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StudyAndShowsTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    // ---------- skip intro and outro ----------

    @Test fun trimMakesAnIntroAndAnOutroThatRunsToTheEnd() {
        val parts = PodcastSmarts.skipParts(ShowTrim(30, 45), 1800.0)
        assertEquals(2, parts.size)
        assertEquals(0.0, parts[0].start, 0.0); assertEquals(30.0, parts[0].end, 0.0); assertEquals("intro", parts[0].kind)
        assertEquals(1755.0, parts[1].start, 0.0); assertEquals(1800.0, parts[1].end, 0.0); assertEquals("outro", parts[1].kind)
    }

    @Test fun trimLeavesShortEpisodesAndUnknownLengthsAlone() {
        // Too short for both: the outro would eat into the intro's minute.
        assertEquals(listOf("intro"), PodcastSmarts.skipParts(ShowTrim(30, 45), 120.0).map { it.kind })
        // No length yet: the intro still goes, the outro cannot be placed.
        assertEquals(listOf("intro"), PodcastSmarts.skipParts(ShowTrim(30, 45), 0.0).map { it.kind })
        assertTrue(PodcastSmarts.skipParts(ShowTrim(), 1800.0).isEmpty())
        assertTrue(PodcastSmarts.skipParts(null, 1800.0).isEmpty())
        // Past five minutes is capped.
        assertEquals(300.0, PodcastSmarts.skipParts(ShowTrim(900, 0), 3600.0)[0].end, 0.0)
    }

    @Test fun startNeverLandsInsideTheIntro() {
        val t = ShowTrim(40, 0)
        assertEquals(40.0, PodcastSmarts.startPast(t, 12.0), 0.0)
        // A fresh start is left to the skip, which says so with Undo.
        assertEquals(0.0, PodcastSmarts.startPast(t, 0.0), 0.0)
        assertEquals(300.0, PodcastSmarts.startPast(t, 300.0), 0.0)
        assertEquals(12.0, PodcastSmarts.startPast(null, 12.0), 0.0)
    }

    @Test fun trimWords() {
        assertEquals("Off", PodcastSmarts.trimWords(0))
        assertEquals("45 s", PodcastSmarts.trimWords(45))
        assertEquals("1:30", PodcastSmarts.trimWords(90))
        assertEquals("Skipped the outro", PodcastSmarts.notice("outro"))
        assertEquals("Skipped the intro", PodcastSmarts.notice("intro"))
    }

    // ---------- smart queue ----------

    @Test fun startedFirstThenLikedShowsTakingTurns() {
        val eps = listOf(
            PodcastSmarts.Ep("busy1", "busy", now - 1 * day),
            PodcastSmarts.Ep("busy2", "busy", now - 2 * day),
            PodcastSmarts.Ep("busy3", "busy", now - 3 * day),
            PodcastSmarts.Ep("loved1", "loved", now - 5 * day),
            PodcastSmarts.Ep("loved2", "loved", now - 6 * day),
            PodcastSmarts.Ep("half", "busy", now - 9 * day, startedSec = 600.0, playedAt = now - day),
            PodcastSmarts.Ep("played", "loved", now - day, done = true),
            PodcastSmarts.Ep("ancient", "loved", now - 400 * day),
        )
        val scores = mapOf("loved" to 5.0, "busy" to 1.0)
        val order = PodcastSmarts.smartOrder(eps, scores, now).map { it.id }
        assertEquals(listOf("half", "loved1", "busy1", "loved2", "busy2", "busy3"), order)
    }

    @Test fun showScoreFavoursRecentFinishes() {
        val recent = PodcastSmarts.showScore(listOf(now - day, now - 2 * day), now)
        val old = PodcastSmarts.showScore(listOf(now - 200 * day, now - 201 * day, now - 202 * day), now)
        assertTrue(recent > old)
        // One finish today counts one; one 30 days ago counts half.
        assertEquals(1.0, PodcastSmarts.showScore(listOf(now), now), 1e-9)
        assertEquals(0.5, PodcastSmarts.showScore(listOf(now - 30 * day), now), 1e-9)
    }

    @Test fun smartOrderStopsAtTheLimit() {
        val eps = (1..50).map { PodcastSmarts.Ep("e$it", "s${it % 3}", now - it * 1000L) }
        assertEquals(8, PodcastSmarts.smartOrder(eps, emptyMap(), now, limit = 8).size)
    }

    // ---------- digest ----------

    @Test fun digestTellsOnlyWhatIsNewSinceLastTimeAndUnplayed() {
        val all = listOf(
            PodcastSmarts.NewEp("A", "New one", "a1", now - 1000),
            PodcastSmarts.NewEp("A", "Old one", "a2", now - 3 * day),
            PodcastSmarts.NewEp("B", "Heard it", "b1", now - 2000),
            PodcastSmarts.NewEp("C", "Before you followed", "c1", now - 5000),
        )
        val fresh = PodcastSmarts.digest(all, since = now - day, followed = mapOf("C" to now - 100)) { it == "b1" }
        assertEquals(listOf("a1"), fresh.map { it.id })
        assertEquals("1 new episode", PodcastSmarts.digestTitle(1))
        assertEquals("4 new episodes", PodcastSmarts.digestTitle(4))
    }

    @Test fun digestLineNamesTheShows() {
        fun ep(show: String) = PodcastSmarts.NewEp(show, "t", show + Math.random(), now)
        assertEquals("From A", PodcastSmarts.digestLine(listOf(ep("A"), ep("A"))))
        assertEquals("From A and B", PodcastSmarts.digestLine(listOf(ep("A"), ep("B"))))
        assertEquals("From A, B and 2 more", PodcastSmarts.digestLine(listOf(ep("A"), ep("B"), ep("C"), ep("D"))))
        assertEquals(listOf("A: t"), PodcastSmarts.digestLines(listOf(ep("A"))))
    }

    // ---------- chapters ----------

    @Test fun chaptersFromAPodcastingTwoFile() {
        val json = """{"version":"1.2.0","chapters":[
            {"startTime":95.5,"title":"News"},
            {"startTime":0,"title":"Intro"},
            {"startTime":120,"title":"","img":"x.png"},
            {"startTime":300,"title":"Picture only","toc":false},
            {"startTime":600,"title":"Questions"}]}"""
        val ch = PodcastSmarts.parseChapters(json)
        assertEquals(listOf("Intro", "News", "Questions"), ch.map { it.title })
        assertEquals(95.5, ch[1].start, 0.0)
        assertTrue(PodcastSmarts.parseChapters("not json").isEmpty())
        assertTrue(PodcastSmarts.parseChapters("[]").isEmpty())
    }

    @Test fun feedKeepsTheChaptersAddress() {
        val xml = """<rss><channel><title>Show</title>
            <item><title>One</title><guid>g1</guid>
            <enclosure url="https://x.test/1.mp3" type="audio/mpeg" length="10"/>
            <podcast:chapters url="https://x.test/1.json" type="application/json+chapters"/>
            </item>
            <item><title>Two</title><guid>g2</guid><enclosure url="https://x.test/2.mp3" type="audio/mpeg"/></item>
            </channel></rss>"""
        val p = Feed.parse(xml)
        assertEquals("https://x.test/1.json", p.items[0].chapters)
        assertEquals("", p.items[1].chapters)
    }

    // ---------- goal ----------

    @Test fun goalStreakRunsToYesterdayUntilTodayIsMet() {
        val today = LocalDate.of(2026, 12, 23)
        val days = mapOf(
            "2026-12-20" to 1300, "2026-12-21" to 1250, "2026-12-22" to 1200, "2026-12-23" to 300,
            "2026-12-18" to 2000,
        )
        // Today 5 of 20 min: the streak still reads 3 (20th to 22nd), not 0.
        assertEquals(3, LearnGoal.streak(days, 20, today))
        // Met today: 4.
        assertEquals(4, LearnGoal.streak(days + ("2026-12-23" to 1200), 20, today))
        assertEquals(0, LearnGoal.streak(days, 0, today))
        assertEquals(3, LearnGoal.best(days, 20))
        assertEquals(0, LearnGoal.streak(emptyMap(), 20, today))
    }

    @Test fun goalWordsAndRing() {
        assertEquals(0.25f, LearnGoal.fraction(300, 20), 1e-6f)
        assertEquals(1f, LearnGoal.fraction(9999, 20), 0f)
        assertEquals("5 of 20 min today", LearnGoal.todayWords(300, 20))
        assertEquals("Goal met: 21 min today", LearnGoal.todayWords(1260, 20))
        assertEquals("15", LearnGoal.ringText(300, 20))
        assertEquals("\u2713", LearnGoal.ringText(1200, 20))
        assertEquals("5 days in a row at your goal. Your best yet", LearnGoal.streakWords(5, 5))
        assertEquals("2 days in a row at your goal. Best: 9", LearnGoal.streakWords(2, 9))
    }

    // ---------- notes ----------

    @Test fun timeLinkGoesWhereTheCursorIs() {
        val link = NoteTime.link("abc", 192.7)
        assertEquals("[3:12](obsilearn://lesson/abc?t=192)", link)
        assertEquals("see $link " to ("see $link ".length), NoteTime.insert("see", 3, 3, link))
        // In the middle of words: spaces either side, the cursor just after.
        val (t, c) = NoteTime.insert("ab cd", 2, 2, "L")
        assertEquals("ab L cd", t)
        assertEquals(4, c)
        // A selection is replaced.
        assertEquals("x L y", NoteTime.insert("x sel y", 2, 5, "L").first)
        assertEquals("L ", NoteTime.insert("", 0, 0, "L").first)
    }

    private fun h(id: String, at: Double, text: String = "words", note: String = "") = Highlight(id, at, at + 3, text, note)

    @Test fun studySheetPutsNotesUnderTheirChapter() {
        val chapters = listOf(Chapter(0.0, "Start"), Chapter(100.0, "Middle"), Chapter(200.0, "End"))
        val rows = StudySheet.rows(listOf(h("c", 250.0), h("a", 10.0), h("b", 150.0), h("b2", 160.0), h("empty", 170.0, text = "")), chapters)
        val shape = rows.map { if (it is StudySheet.Row.Heading) "#" + it.title else (it as StudySheet.Row.Note).h.id }
        assertEquals(listOf("#Start", "a", "#Middle", "b", "b2", "#End", "c"), shape)
        // For editing, the empty one stays.
        assertTrue(StudySheet.rows(listOf(h("empty", 170.0, text = "")), chapters, all = true).any { it is StudySheet.Row.Note })
        assertEquals("2 highlights, 1 with your notes", StudySheet.countWords(listOf(h("a", 1.0), h("b", 2.0, note = "mine"))))
    }

    @Test fun studySheetWithNoChaptersIsJustTheNotes() {
        val rows = StudySheet.rows(listOf(h("a", 5.0)), emptyList())
        assertEquals(1, rows.size)
    }

    // ---------- where was I ----------

    @Test fun whereWasICountsRowsTheWayThePageDoes() {
        val mods = listOf(
            CourseJump.Shown(listOf("a1", "a2"), open = true, hasFiles = true),
            CourseJump.Shown(listOf("b1", "b2", "b3"), open = false, hasFiles = false),
            CourseJump.Shown(listOf("c1", "c2"), open = true, hasFiles = false),
        )
        // head, fold, [A header, a1, a2, files], [B header], [C header, c1, c2]
        assertEquals(3, CourseJump.index(mods, "a1", head = true, fold = true))
        assertEquals(9, CourseJump.index(mods, "c2", head = true, fold = true))
        assertEquals(null, CourseJump.index(mods, "b2", head = true, fold = true))
        assertEquals(1, CourseJump.index(listOf(CourseJump.Shown(listOf("x"), true, false)), "x", head = false, fold = false))
    }

    // ---------- queue drag ----------

    @Test fun dragMovesOnePlaceOncePulledFarEnough() {
        assertEquals(2 to 0f, QueueDragMath.step(0f, 100f, 2, 5))
        assertEquals(2 to 50f, QueueDragMath.step(50f, 100f, 2, 5))
        assertEquals(3 to -30f, QueueDragMath.step(70f, 100f, 2, 5))
        assertEquals(1 to 30f, QueueDragMath.step(-70f, 100f, 2, 5))
        // Not past the ends.
        assertEquals(5 to 90f, QueueDragMath.step(90f, 100f, 5, 5))
        assertEquals(0 to -90f, QueueDragMath.step(-90f, 100f, 0, 5))
        // Before the row is measured nothing moves.
        assertEquals(2 to 70f, QueueDragMath.step(70f, 0f, 2, 5))
    }

    @Test fun theDigestMovesOnOnlyWhenItIsSureOfWhatItTold() {
        val ep = PodcastSmarts.NewEp("A", "New", "a1", 500L)
        // A full scan with nothing new, or with its notice up: from now.
        assertEquals(1000L, PodcastSmarts.nextDigestAt(100L, 1000L, scanned = true, shown = emptyList(), posted = false))
        assertEquals(1000L, PodcastSmarts.nextDigestAt(100L, 1000L, scanned = true, shown = listOf(ep), posted = true))
        // Cut short: only to the newest it showed, or not at all when it showed nothing.
        assertEquals(500L, PodcastSmarts.nextDigestAt(100L, 1000L, scanned = false, shown = listOf(ep), posted = true))
        assertEquals(100L, PodcastSmarts.nextDigestAt(100L, 1000L, scanned = false, shown = emptyList(), posted = false))
        // Notices off: nothing is skipped unseen.
        assertEquals(100L, PodcastSmarts.nextDigestAt(100L, 1000L, scanned = true, shown = listOf(ep), posted = false))
    }
}
