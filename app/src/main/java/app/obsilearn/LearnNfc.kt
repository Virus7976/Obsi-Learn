package app.obsilearn

import app.obsi.core.Brand
import app.obsi.core.link.Links
import app.obsi.core.nfc.NfcActions
import app.obsi.core.nfc.NfcDefaults
import app.obsi.core.nfc.NfcOption
import app.obsi.core.nfc.NfcParam
import app.obsi.core.nfc.NfcResult
import app.obsi.core.nfc.NfcScreens
import app.obsi.core.nfc.ParamKind
import app.obsilearn.data.Course
import app.obsilearn.data.Lesson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ObsiLearn's own NFC tag actions, beside the ones every Obsi app has (Continue, Open a lesson, Play or pause, Sleep
 * timer…): its screens, a course, the next lesson, the queue, and a podcast.
 */
object LearnNfc {
    fun register(learn: ObsiLearnApp) {
        NfcScreens.offer(
            "podcasts" to "Podcasts",
            "sources" to "Sources",
            "notes" to "Notes in your vault",
            "highlights" to "Highlights",
            "stats" to "Stats",
            "review" to "Review",
        )
        NfcActions.register(
            "course", "Open a course", "Opens one course, at the lesson you are on.",
            params = listOf(NfcParam("course", "Course", ParamKind.Pick)),
            front = true,
            // Courses you played last first, podcasts after them: a tag made from an idea guesses the course you are on.
            options = { ctx, _ ->
                // Asked from another app's Tags screen, this app may have just started: wait for the courses.
                withTimeoutOrNull(5_000L) { learn.courses.awaitLoaded() }
                val recent = learn.recent(ctx.applicationContext, 60).mapNotNull { learn.courses.find(it.id)?.first?.id }.distinct()
                learn.courses.courses
                    .sortedWith(compareBy<Course>({ learn.isFeed(it) }, { recent.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }))
                    .map { c -> NfcOption(c.id, c.title, if (c.lessons.size == 1) "1 lesson" else "${c.lessons.size} lessons") }
            },
        ) { call ->
            val id = call.arg("course")
            if (learn.courses.courses.none { it.id == id }) return@register NfcResult.fail("That course is not here any more.")
            learn.openCourseAsk.value = id
            NfcDefaults.openApp(call.context)
            NfcResult.done("Opened ${call.label("course").take(40)}")
        }
        NfcActions.register("nextlesson", "Play the next lesson", "The lesson after the one you played last, in its course.", front = true) { call ->
            val last = learn.recent(call.context.applicationContext, 1).firstOrNull() ?: return@register NfcResult.fail("Play a lesson first.")
            var next = learn.nextLesson(last.id)
            var guard = 0
            while (next != null && !learn.playable(next.id) && guard++ < 200) next = learn.nextLesson(next.id)
            if (next == null) return@register NfcResult.fail("That was the last lesson of the course.")
            Links.openIn(call.context, Brand.app, next.id)
            NfcResult.done("Playing ${next.title.take(40)}")
        }
        NfcActions.register("queue", "Play the queue", "Opens the first lesson in your queue.", front = true) { call ->
            val first = learn.queue.ids.value.firstOrNull() ?: return@register NfcResult.fail("The queue is empty.")
            Links.openIn(call.context, Brand.app, first)
            NfcResult.done("Playing the queue")
        }
        NfcActions.register(
            "podcast", "Play a podcast", "Picks up the episode you were in the middle of, else plays the newest one you have not heard.",
            params = listOf(NfcParam("show", "Show", ParamKind.Pick, hint = "Empty: any show you follow", optional = true)),
            front = true,
            options = { _, _ ->
                withContext(Dispatchers.IO) {
                    learn.courses.awaitLoaded()
                    shows(learn).sortedByDescending { c -> c.lessons.maxOfOrNull { it.published } ?: 0L }.map { c ->
                        val newest = c.lessons.filter { it.media.isNotBlank() }.maxByOrNull { it.published }
                        NfcOption(c.id, c.title, newest?.let { "Newest: ${it.title.take(50)}" }.orEmpty())
                    }
                }
            },
        ) { call ->
            val ep = withContext(Dispatchers.IO) {
                learn.courses.awaitLoaded()
                val id = call.arg("show")
                val from = if (id.isBlank()) shows(learn) else shows(learn).filter { it.id == id }
                if (id.isNotBlank() && from.isEmpty()) return@withContext null
                pickEpisode(learn, from)
            } ?: return@register NfcResult.fail(if (call.arg("show").isBlank()) "No episode to play. Follow a podcast first." else "That show is not here any more, or has nothing new.")
            Links.openIn(call.context, Brand.app, ep.id)
            NfcResult.done("Playing ${ep.title.take(40)}")
        }
    }

    /** The podcasts you follow, without private ones. */
    private fun shows(learn: ObsiLearnApp): List<Course> = learn.courses.courses.filter { learn.isFeed(it) && !learn.inPrivateFolder(it) }

    /** The episode you were in the middle of (the latest one), else the newest you have not heard. */
    private fun pickEpisode(learn: ObsiLearnApp, from: List<Course>): Lesson? {
        val eps = from.flatMap { it.lessons }.filter { it.media.isNotBlank() }
        val saved = eps.associate { it.id to learn.library.get(it.id) }
        val going = eps.filter { e -> saved[e.id]?.let { !it.done && it.positionSec > 5 } == true }
            .maxByOrNull { e -> saved[e.id]?.playedAt ?: 0L }
        return going ?: eps.filter { saved[it.id]?.done != true }.maxByOrNull { it.published }
    }
}
