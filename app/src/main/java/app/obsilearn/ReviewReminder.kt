package app.obsilearn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.obsi.core.ReviewReminders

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
        if (s.reviewReminder) ReviewReminder.post(app)
    }
}
