package app.obsilearn

import app.obsi.core.notify.NoticeIds
import app.obsi.core.notify.ObsiNotify
import app.obsi.core.notify.NoticePools
import app.obsi.core.notify.ObsiReminders
import app.obsi.core.notify.ObsiWords
import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Auto-save found a new note with fields still to fill. With the app in the background, this
 * notification asks for them. Tapping it opens the save sheet for that video.
 */
object SaveAsk {
    private const val CHANNEL = "save-ask"
    private const val NOTIFICATION = NoticeIds.SAVE_ASK
    const val EXTRA_SAVE = "app.obsilearn.SAVE_VIDEO"

    fun post(app: ObsiLearnApp, id: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val video = app.library.get(id) ?: return
        val nm = ObsiNotify.ensure(
            app, CHANNEL, "Notes to finish", NotificationManager.IMPORTANCE_DEFAULT,
            "When a lesson saved in the background still needs your details.",
        ) ?: return
        val open = PendingIntent.getActivity(
            app, NOTIFICATION, Intent(app, MainActivity::class.java).putExtra(EXTRA_SAVE, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val plain = "Finish your note"
        val said = ObsiWords.say(
            app, NoticePools.SAVE_ASK, NoticePools.saveAsk,
            NoticePools.item(video.meta.title, video.meta.title),
        )
        val b = ObsiNotify.builder(app, CHANNEL, R.drawable.ic_highlight)
            .setContentTitle(said?.title ?: plain)
            .setContentText(said?.text ?: "Add your details to save ${video.meta.title}.")
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setGroup(ObsiReminders.GROUP)
        // A locked phone says a note waits, not which lesson.
        ObsiNotify.lockScreenSafe(app, b, CHANNEL, plain, icon = R.drawable.ic_highlight)
        nm.notify(NOTIFICATION, b.build())
        ObsiReminders.settle(app, CHANNEL, R.drawable.ic_highlight)
    }

    fun clear(app: ObsiLearnApp) {
        app.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
        ObsiReminders.settle(app, CHANNEL, R.drawable.ic_highlight)
    }
}
