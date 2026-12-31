package app.obsilearn

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.obsi.core.ReviewReminders
import app.obsi.core.notify.NoticeIds
import app.obsi.core.notify.NoticePools
import app.obsi.core.notify.ObsiNotify
import app.obsi.core.notify.ObsiReminders
import app.obsi.core.notify.ObsiWords
import app.obsilearn.data.PodcastSmarts
import app.obsilearn.ui.privateLessonIds
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * New episodes, once a day, in one notification (Settings > Courses and transcripts > Podcasts). At the hour
 * you pick, every show is read again; what came out since the last one, and you have not played, is told
 * in one line per episode. Nothing new: nothing is posted. The shows that came out today are read once more
 * when you open the app, as before.
 */
object EpisodeDigest {
    const val ACTION = "app.obsilearn.EPISODES"
    const val EXTRA_PODCASTS = "obsilearn.open_podcasts"
    private const val CHANNEL = "episodes"
    private const val NOTIFICATION = NoticeIds.EPISODES

    /** Sets the daily alarm to match the settings. Safe to call again and again. */
    fun schedule(context: Context, on: Boolean, hour: Int) =
        ReviewReminders.schedule(context, EpisodeDigestReceiver::class.java, ACTION, on, hour)

    /** Reads every show (at most [readMs]), then posts what is new since the last digest. */
    suspend fun run(app: ObsiLearnApp, readMs: Long = 25_000L) {
        app.courses.awaitLoaded()
        app.library.awaitLoaded()
        val scanned = withTimeoutOrNull(readMs) { app.courses.scanAll(skip = { it.kind != "feed" }); true } == true
        val l = app.learn.value
        val now = System.currentTimeMillis()
        // The first digest tells only the last day, not the whole back catalogue.
        val since = l.digestAt.takeIf { it > 0 } ?: (now - 24L * 60 * 60 * 1000)
        val sources = app.courses.state.value.sources.filter { it.kind == "feed" }.associateBy { it.id }
        // Private shows, and shows in a private folder, stay out of a notification anyone could read.
        val shows = app.courses.state.value.courses.filter { it.sourceId in sources && !it.hidden && !app.inPrivateFolder(it) }
        val hiddenIds = privateLessonIds(app)
        val all = shows.flatMap { c ->
            c.lessons.filter { it.id !in hiddenIds }.map { e -> PodcastSmarts.NewEp(c.title, e.title, e.id, e.published) }
        }
        val followed = shows.associate { c -> c.title to (sources[c.sourceId]?.addedAt ?: 0L) }
        val fresh = PodcastSmarts.digest(all, since, followed) { id -> app.library.get(id)?.let { it.done || it.positionSec >= 5 } == true }
        val posted = fresh.isNotEmpty() && runCatching { post(app, fresh) }.getOrDefault(false)
        val next = PodcastSmarts.nextDigestAt(l.digestAt, now, scanned, fresh, posted)
        if (next != l.digestAt) app.learn.update { it.copy(digestAt = next) }
    }

    /** True when the notice went up. */
    private fun post(context: Context, eps: List<PodcastSmarts.NewEp>): Boolean {
        if (!ObsiNotify.canPost(context)) return false
        val nm = ObsiNotify.ensure(
            context, CHANNEL, "New episodes", NotificationManager.IMPORTANCE_DEFAULT,
            "Once a day, the new episodes of the shows you follow.", badge = true,
        ) ?: return false
        val open = PendingIntent.getActivity(
            context, NOTIFICATION, Intent(context, MainActivity::class.java).putExtra(EXTRA_PODCASTS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Said a new way each day (Settings › Notifications › Wording), from what really came out.
        val plain = PodcastSmarts.digestTitle(eps.size)
        val line = PodcastSmarts.digestLine(eps)
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val said = ObsiWords.say(
            context, NoticePools.EPISODES, NoticePools.episodes,
            mapOf(
                "eps" to plain, "count" to eps.size.toString(), "shows" to line,
                "show" to NoticePools.name(eps.firstOrNull()?.show.orEmpty()), "part" to NoticePools.partOf(hour),
            ),
        )
        val title = said?.title ?: plain
        val text = said?.text?.ifBlank { null } ?: line
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        PodcastSmarts.digestLines(eps).forEach { style.addLine(it) }
        if (eps.size > 6) style.setSummaryText("and ${eps.size - 6} more")
        val b = ObsiNotify.builder(context, CHANNEL, R.drawable.ic_highlight)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(style)
            .setContentIntent(open)
            .setNumber(eps.size)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(ObsiReminders.GROUP)
        nm.notify(NOTIFICATION, b.build())
        ObsiReminders.settle(context, CHANNEL, R.drawable.ic_highlight)
        return true
    }
}

class EpisodeDigestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as ObsiLearnApp
        val l = app.learn.value
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            EpisodeDigest.schedule(app, l.episodeDigest, l.digestHour)
            return
        }
        if (!l.episodeDigest) return
        // Reading the feeds takes a few seconds: the broadcast is held open while it runs.
        val done = goAsync()
        app.appScope.launch {
            try { runCatching { EpisodeDigest.run(app) } } finally { done.finish() }
        }
    }
}
