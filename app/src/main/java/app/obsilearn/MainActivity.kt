package app.obsilearn

import app.obsi.core.export.ObsiFile
import app.obsi.core.ui.AppLockGate
import app.obsi.core.widget.WidgetActions

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import android.content.Intent
import androidx.core.content.IntentCompat
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.obsilearn.ui.AppRoot

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<String?>(null)
    private var routedAway = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ObsiLearnApp
        app.player.connectService(this)
        // A .obsi file (a lesson with its highlights, from Save and share) opens that lesson; it is not a link.
        val obsiFile = savedInstanceState == null && ObsiFile.openInBackground(this, intent)
        // A restart (like a turn of the phone) must not send the same link again.
        if (savedInstanceState == null && !obsiFile) incoming = linkFrom(intent)
        // Opened only to pass a link on: step out of the way.
        if (routedAway) { finish(); return }
        openFrom(intent)
        WidgetActions.take(intent)
        if (intent?.getBooleanExtra(ReviewReminder.EXTRA_REVIEW, false) == true) app.openReview.value = true
        if (intent?.getBooleanExtra(EpisodeDigest.EXTRA_PODCASTS, false) == true) app.openPodcasts.value = true
        if (intent?.getBooleanExtra(EXTRA_NOW_PLAYING, false) == true) app.openNowPlaying.value = true
        intent?.getStringExtra(SaveAsk.EXTRA_SAVE)?.let { app.askSave.value = it }
        setContent {
            // Settings › Private: the whole-app lock, when it is on, and the lock setup for a first "Make private".
            AppLockGate(app.settings) { AppRoot(app, incoming) { incoming = null } }
        }
    }

    override fun onResume() {
        super.onResume()
        // The notification says this: open the app to unlock.
        (application as ObsiLearnApp).player.phoneUnlocked()
        // Another phone may have moved on in a course. Its notes in the vault say so.
        (application as ObsiLearnApp).pullProgressNotes()
    }

    override fun onStart() {
        super.onStart()
        val app = application as ObsiLearnApp
        app.inForeground = true
        // The sheet is about to show, so the notification has done its job.
        if (app.askSave.value != null) SaveAsk.clear(app)
    }

    override fun onStop() {
        super.onStop()
        (application as ObsiLearnApp).inForeground = false
        (application as ObsiLearnApp).player.savePosition()
    }

    /** Leaving the app while a lesson's video plays: it goes on in a small window. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        app.obsilearn.ui.Pip.maybeEnter(this, application as ObsiLearnApp)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        app.obsilearn.ui.Pip.on.value = isInPictureInPictureMode
        // The small window was closed with its X: the lesson stops, like closing a video anywhere else.
        if (!isInPictureInPictureMode && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) {
            (application as ObsiLearnApp).player.pause()
        }
    }

    /** While a file is open, the volume keys can turn its pages. On a lesson, a keyboard's keys work the player. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        app.obsi.core.ui.ReaderKeys.handle(event) || app.obsi.core.ui.MediaKeys.handle(event) || super.dispatchKeyEvent(event)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(ReviewReminder.EXTRA_REVIEW, false)) (application as ObsiLearnApp).openReview.value = true
        if (intent.getBooleanExtra(EpisodeDigest.EXTRA_PODCASTS, false)) (application as ObsiLearnApp).openPodcasts.value = true
        if (intent.getBooleanExtra(EXTRA_NOW_PLAYING, false)) (application as ObsiLearnApp).openNowPlaying.value = true
        intent.getStringExtra(SaveAsk.EXTRA_SAVE)?.let { (application as ObsiLearnApp).askSave.value = it }
        if (ObsiFile.openInBackground(this, intent)) return
        linkFrom(intent)?.let { incoming = it }
        openFrom(intent)
        WidgetActions.take(intent)
    }

    companion object {
        const val EXTRA_NOW_PLAYING = "app.obsilearn.NOW_PLAYING"
    }

    /**
     * A lesson link from a note (obsilearn://lesson/<id>?t=<second>) opens that lesson there.
     * A video file or a link to one is returned, to be added as a lesson.
     */
    private fun linkFrom(intent: Intent?): String? {
        intent ?: return null
        // Several files shared at once: the video and audio ones become one course. One of them alone is like one file.
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            val files = sharedFiles(intent)
            when {
                files.size == 1 -> return fileFrom(intent, android.net.Uri.parse(files[0]))
                files.size > 1 -> (application as ObsiLearnApp).addSharedCourse(files)
                else -> say("Could not open those files. Share them from a file app.")
            }
            return null
        }
        // A file shared here (a video, a song, a PDF): a lesson, or handed to the app that opens it.
        if (intent.action == Intent.ACTION_SEND && intent.getStringExtra(Intent.EXTRA_TEXT).isNullOrBlank()) {
            @Suppress("DEPRECATION")
            val stream = (intent.getParcelableExtra(Intent.EXTRA_STREAM) as? android.net.Uri) ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (stream != null) return fileFrom(intent, stream)
        }
        val text = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        } ?: return null
        // A podcast (its feed, or its Apple Podcasts or Overcast page): follow the show.
        Links.firstLink(text)?.let { MediaRoute.podcast(it) }?.let { show ->
            IncomingFeed.follow(application as ObsiLearnApp, show)
            return null
        }
        val uri = android.net.Uri.parse(text.trim())
        if (uri.scheme.equals(Links.LEARN, ignoreCase = true)) {
            // obsilearn://lesson/<id>?t=, obsilearn://file/<id>?t= (what notes hold) or obsilearn://open?id=<id>&t=.
            // A link it cannot read is dropped, never added as a lesson.
            val open = Links.parseOpen(text)?.takeIf { it.scheme == Links.LEARN } ?: return null
            (application as ObsiLearnApp).openItem.value = open.id to open.at
            return null
        }
        if (uri.scheme == "content") return text.trim()
        // An article or video site link goes to the app that reads it, when that app is on the phone.
        if (app.obsi.core.link.Links.route(this, intent, text)) { routedAway = true; return null }
        val link = app.obsi.core.link.Links.firstLink(text)
        if (link == null) { say("There is no link in that text. Share a link to a video or audio file."); return null }
        // A YouTube video or a web page with no app here to read it: ObsiLearn plays files, so it says so.
        val to = app.obsi.core.link.Links.target(text)
        if (to != null && to != app.obsi.core.Brand.app && intent.getStringExtra(app.obsi.core.link.Links.EXTRA_FROM) == null) {
            say(
                if (to == app.obsi.core.ObsiApp.Tube) "That is a YouTube video. ObsiLearn adds video and audio files, so it cannot add this. ObsiTube opens YouTube videos."
                else "That is a web page. ObsiLearn adds video and audio files, so it cannot add this. ObsiRead opens web pages.",
            )
            return null
        }
        return link
    }

    /** The files in a share of several, as content addresses. */
    private fun sharedFiles(intent: Intent): List<String> {
        val streams = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java).orEmpty()
        // Some apps put the files only in the clip.
        val clip = intent.clipData?.let { c -> (0 until c.itemCount).mapNotNull { c.getItemAt(it).uri } }.orEmpty()
        return streams.ifEmpty { clip }
            .filter { it.scheme == "content" || it.scheme == "file" }
            .map { it.toString() }
            .distinct()
    }

    private fun say(text: String) = android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show()

    /** A shared file: video and audio become a lesson. A book or document goes to ObsiRead. */
    private fun fileFrom(intent: Intent, uri: android.net.Uri): String? {
        val mime = Links.fileType(this, intent, uri)
        val name = Links.fileName(this, uri)
        if (Links.routeFile(this, intent, uri, mime, name)) { routedAway = true; return null }
        val to = MediaRoute.forFile(mime, name)
        if (to == app.obsi.core.ObsiApp.Read) { say("That is a document. ObsiRead opens documents. Get ObsiRead to read it."); return null }
        if (uri.scheme != "content") { say("Could not open that file. Share it from a file app."); return null }
        return uri.toString()
    }

    /** Another Obsi app asked to open one of our videos, at a highlight. */
    private fun openFrom(intent: Intent?) {
        // An answer you asked for, from another app's search: its Ask page.
        if (Links.takeAsk(this, intent)) return
        // The read-aloud notification was tapped: open the file being read.
        if (intent?.getBooleanExtra(app.obsi.core.speech.ReadAloudService.EXTRA_OPEN, false) == true) {
            intent.removeExtra(app.obsi.core.speech.ReadAloudService.EXTRA_OPEN)
            app.obsi.core.speech.ReadAloud.peek()?.ui?.value?.docId?.takeIf { it.isNotBlank() }?.let {
                (application as ObsiLearnApp).openItem.value = it to -1.0
            }
            return
        }
        val id = intent?.getStringExtra(app.obsi.core.link.Links.EXTRA_OPEN_ID) ?: return
        val at = intent.getStringExtra(app.obsi.core.link.Links.EXTRA_OPEN_AT)?.toDoubleOrNull() ?: -1.0
        intent.removeExtra(app.obsi.core.link.Links.EXTRA_OPEN_ID)
        (application as ObsiLearnApp).openItem.value = id to at
    }
}
