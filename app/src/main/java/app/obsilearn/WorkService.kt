package app.obsilearn

import app.obsi.core.notify.NoticeIds
import app.obsi.core.notify.ObsiNotify
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps the app running while it saves lessons or makes transcripts, so a long course
 * carries on with the screen off. It stops by itself when the work is done.
 */
class WorkService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // Foreground at once: Android ends the app when a service started this way does not say so in time,
        // even when it is told to stop a moment later.
        goForeground(lastCount.coerceAtLeast(1))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = intent?.getIntExtra(EXTRA_COUNT, 0) ?: 0
        // Every start is answered with startForeground first, also one that only says the work is done.
        goForeground(n.coerceAtLeast(1))
        // Only when no newer start came in meanwhile: that one is new work.
        if (n <= 0) stopNow(startId)
        return START_NOT_STICKY
    }

    /** Android's time limit for this kind of work ran out (Android 14 and later): stop, the app carries on next time it opens. */
    override fun onTimeout(startId: Int) { stopNow() }

    override fun onTimeout(startId: Int, fgsType: Int) { stopNow() }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    private fun stopNow(startId: Int? = null) {
        if (startId != null) { if (stopSelfResult(startId)) runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }; return }
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun goForeground(n: Int) {
        // The same "Background work" channel and look as every other job notice (core ObsiNotify). It made its own
        // channel with the same id before, which renamed the channel back and forth.
        ObsiNotify.ensure(this, CHANNEL.id, CHANNEL.label, CHANNEL.importance, CHANNEL.about)
        val note: Notification = ObsiNotify.builder(this, CHANNEL.id)
            .setContentTitle(if (n == 1) "Working on 1 lesson" else "Working on $n lessons")
            .setContentText("Saving for offline, or making transcripts.")
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(0, 0, true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        runCatching { ServiceCompat.startForeground(this, ID, note, type) }.onFailure { stopSelf() }
    }

    companion object {
        private val CHANNEL = ObsiNotify.Channel.Work
        /** Its own slot: it shared 7301 with the Review nudge, and stopping took the nudge down too. */
        private const val ID = NoticeIds.LEARN_WORK
        private const val EXTRA_COUNT = "count"
        /** How long the count must stay at 0 before the service stops: work that ends and starts again does not flap it. */
        private const val STOP_AFTER_MS = 3_000L

        /** Started and not yet destroyed. */
        @Volatile private var running = false
        @Volatile private var lastCount = 0
        private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
        private var stopping: Runnable? = null

        /** Starts the service with the number of lessons in work, or stops it a little after the count reaches 0. */
        fun update(context: Context, count: Int) {
            val app = context.applicationContext
            main.post {
                lastCount = count
                stopping?.let { main.removeCallbacks(it) }
                stopping = null
                if (count > 0) {
                    runCatching { ContextCompat.startForegroundService(app, Intent(app, WorkService::class.java).putExtra(EXTRA_COUNT, count)); running = true }
                    return@post
                }
                if (!running) return@post
                // The service is told through its own start, so it always calls startForeground before it stops.
                val r = Runnable {
                    stopping = null
                    if (lastCount <= 0 && running) runCatching { app.startService(Intent(app, WorkService::class.java).putExtra(EXTRA_COUNT, 0)) }
                        .onFailure { runCatching { app.stopService(Intent(app, WorkService::class.java)) } }
                }
                stopping = r
                main.postDelayed(r, STOP_AFTER_MS)
            }
        }
    }
}
