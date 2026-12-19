package app.obsilearn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.obsi.core.ReviewReminders
import kotlinx.coroutines.launch

/** The daily Review nudge (Settings > Review). The work is shared by every Obsi app, in obsi-core. */
object ReviewReminder {
    const val EXTRA_REVIEW = ReviewReminders.EXTRA_REVIEW

    /** Sets the alarm to match the settings. Safe to call again and again. */
    fun schedule(context: Context, on: Boolean, hour: Int) =
        ReviewReminders.schedule(context, ReviewReceiver::class.java, "app.obsilearn.REVIEW", on, hour)

    fun post(app: ObsiLearnApp) = ReviewReminders.post(app, app.reviews, app.library.videos.value, { it.meta.title }, MainActivity::class.java, R.drawable.ic_highlight)
}

class ReviewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as ObsiLearnApp
        val s = app.settings.value
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ReviewReminder.schedule(app, s.reviewReminder, s.reviewHour)
            return
        }
        if (!s.reviewReminder) return
        // The alarm can start the app cold: the library is read off the main thread first, so the count is right.
        val done = goAsync()
        app.appScope.launch {
            try { app.library.awaitLoaded(); ReviewReminder.post(app) } finally { done.finish() }
        }
    }
}
