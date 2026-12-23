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

/**
 * ObsiLearn's own NFC tag actions, beside the ones every Obsi app has (Continue, Open a lesson, Play or pause, Sleep
 * timer…): its screens, a course, the next lesson, and the queue.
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
            options = { _, _ -> learn.courses.courses.map { c -> NfcOption(c.id, c.title, if (c.lessons.size == 1) "1 lesson" else "${c.lessons.size} lessons") } },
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
    }
}
