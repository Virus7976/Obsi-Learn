package app.obsilearn.player

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.obsi.core.data.AppSettings
import app.obsilearn.data.LessonStreams
import app.obsilearn.data.RoutingDataSource
import app.obsilearn.data.Smb
import app.obsilearn.data.Streams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerState(
    val videoId: String? = null,
    val title: String = "",
    val author: String = "",
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val loading: Boolean = false,
    val ended: Boolean = false,
    val positionSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val speed: Float = 1f,
    val error: String? = null,
    val videoOn: Boolean = false,
    val canWatch: Boolean = false,
    /** Every source was asked for a picture and none had one. Only the sound can play. */
    val noPicture: Boolean = false,
    /** Which fallback tier is playing right now. */
    val via: String = "",
)

/**
 * The one player for the whole app. It lives here, not in a screen, so audio keeps going when
 * the screen goes away. Sources come from [LessonStreams]; if one dies, the next one takes over
 * at the same spot.
 */
class PlayerHost(
    private val app: Application,
    private val finder: LessonStreams,
    private val settings: () -> AppSettings,
) {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _locked = MutableStateFlow(false)

    /**
     * Touch lock, for a phone in a pocket. While it is on, the notification, the lock screen card and
     * the headset buttons cannot pause, skip or seek. The screens in the app still work.
     */
    val locked: StateFlow<Boolean> = _locked.asStateFlow()
    fun setLocked(on: Boolean) { _locked.value = on }

    private val keyguard = app.getSystemService(android.app.KeyguardManager::class.java)
    private val power = app.getSystemService(android.os.PowerManager::class.java)

    /** True while the phone is locked. The lock button on the media card exists only then. */
    val phoneLocked = MutableStateFlow(false)

    /** The phone is open in your hand, so no touch protection is needed. */
    fun phoneUnlocked() {
        phoneLocked.value = false
        _locked.value = false
    }

    private val http = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)

    val exo: ExoPlayer by lazy {
        ExoPlayer.Builder(app)
            // Plays files on the phone (content:// and file://) as well as from the network.
            .setMediaSourceFactory(DefaultMediaSourceFactory(
                RoutingDataSource.Factory(
                    androidx.media3.datasource.DefaultDataSource.Factory(app, http),
                    Smb.Factory { u: String -> finder.sourceFor(u) },
                ),
            ))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Without this the player never hears about volume changes, so Pause on mute cannot work.
            .setDeviceVolumeControlEnabled(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { it.addListener(listener) }
    }

    /** The picture shown on the lock screen and in the notification, for a lesson id. */
    var artworkFor: ((String) -> String?)? = null

    /** Called when a video plays to its end and nothing was waiting after it. The queue hooks in here. */
    var onEnded: (() -> Unit)? = null

    /** What plays after a lesson: the next in the queue, or else the next in the course. */
    class Upcoming(val id: String, val title: String, val author: String, val startSec: Double)

    /** Asked for what plays after [current]. Null when nothing does. */
    var upNext: ((current: String) -> Upcoming?)? = null

    /** Called when the player went on to the next lesson by itself: the one that ended, the one that started. */
    var onAdvanced: ((ended: String, started: String) -> Unit)? = null

    /**
     * The next lesson, already in the player's own list behind this one. Like a music player, it is found
     * before this lesson ends, so the player goes on by itself, with no gap, even when the app is closed.
     */
    private class Ahead(val next: Upcoming, val streams: Streams, val useVideo: Boolean)
    private var ahead: Ahead? = null
    private var aheadJob: Job? = null
    /** "this lesson > next lesson", once tried. A lookup that failed is not tried again every second. */
    private var aheadKey: String? = null

    /** Called with the video id and second to keep, while playing and whenever playback stops or moves on. */
    var onPosition: ((String, Double) -> Unit)? = null

    /** Called once per lesson with its length in seconds, as soon as the player knows it. */
    var onDuration: ((String, Double) -> Unit)? = null
    private var durationFor: String? = null

    /** Turns what went wrong while finding a lesson's source into words. Set by the app. */
    var explain: ((Throwable) -> String)? = null

    /** Called once when a video gets within the last 5 percent, so a playlist can drop it. */
    var onWatched: ((String) -> Unit)? = null
    private var watchedId: String? = null

    private var controllerFuture: Any? = null
    private var queue: ReceiveChannel<Streams>? = null
    private var current: Streams? = null
    private var job: Job? = null
    private var pausedByMute = false
    private var lastSave = 0L

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) main.post { onEnded?.invoke() }
            _state.update {
                it.copy(
                    buffering = playbackState == Player.STATE_BUFFERING,
                    ended = playbackState == Player.STATE_ENDED,
                    durationSec = exo.duration.takeIf { d -> d != C.TIME_UNSET }?.div(1000.0) ?: it.durationSec,
                )
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(playing = isPlaying) }
            if (isPlaying) kickPoll()
            if (!isPlaying) savePosition()
        }

        override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
            val silent = volume <= 0 || muted
            if (silent && exo.playWhenReady && settings().pauseOnMute) {
                pausedByMute = true
                exo.pause()
            } else if (!silent && pausedByMute) {
                pausedByMute = false
                if (settings().pauseOnMute && !exo.playWhenReady) exo.play()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // You pressed play yourself, so the volume no longer decides.
            if (playWhenReady) { pausedByMute = false; kickPoll() }
        }

        override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
            _state.update { it.copy(speed = playbackParameters.speed) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) return
            val a = ahead ?: return
            if (mediaItem?.mediaId != a.next.id) return
            val ended = _state.value.videoId ?: return
            ahead = null
            aheadKey = null
            // Only the playing lesson stays in the list. The next one is added near its end.
            if (exo.currentMediaItemIndex > 0) exo.removeMediaItems(0, exo.currentMediaItemIndex)
            job?.cancel()
            queue?.cancel()
            queue = null
            current = a.streams
            watchedId = null
            // It starts where you stopped, like opening it yourself.
            if (a.next.startSec > 1) exo.seekTo((a.next.startSec * 1000).toLong())
            _state.value = PlayerState(
                videoId = a.next.id, title = a.next.title, author = a.next.author, playing = exo.isPlaying, speed = _state.value.speed,
                positionSec = a.next.startSec, videoOn = a.useVideo, canWatch = a.streams.videoUrl != null || a.streams.via == "saved", via = a.streams.via,
            )
            main.post { onAdvanced?.invoke(ended, a.next.id) }
        }

        override fun onPlayerError(error: PlaybackException) {
            // This source died. Move to the next one and carry on from the same second.
            next(exo.currentPosition / 1000.0, error.errorCodeName, error)
        }
    }

    private val poll = object : Runnable {
        override fun run() {
            // The unlock broadcast did not always arrive on the test phone, so ask directly.
            if (phoneLocked.value && power?.isInteractive == true && keyguard?.isKeyguardLocked == false) phoneUnlocked()
            val st = _state.value
            // While a source loads, or after every source failed, the player has no position. The last good one stays.
            if (st.videoId != null && !st.loading && st.error == null && exo.mediaItemCount > 0) {
                val pos = exo.currentPosition / 1000.0
                val dur = exo.duration.takeIf { it != C.TIME_UNSET }?.div(1000.0)
                val vid = _state.value.videoId
                if (dur != null && dur > 60 && vid != null) {
                    if (pos >= dur * 0.95 && watchedId != vid) { watchedId = vid; onWatched?.invoke(vid) }
                    else if (pos < dur * 0.5 && watchedId == vid) watchedId = null
                }
                _state.update { s ->
                    if (kotlin.math.abs(s.positionSec - pos) < 0.04 && (dur == null || dur == s.durationSec)) s
                    else s.copy(positionSec = pos, durationSec = dur ?: s.durationSec)
                }
                if (dur != null && dur > 0 && vid != null && durationFor != vid) { durationFor = vid; onDuration?.invoke(vid, dur) }
                val now = android.os.SystemClock.uptimeMillis()
                if (exo.isPlaying && now - lastSave >= SAVE_EVERY_MS) { lastSave = now; savePosition() }
                if (exo.isPlaying && dur != null && dur - pos <= AHEAD_SEC) loadAhead()
            }
            // Paused, nothing moves: the check stops until play is pressed, so a paused phone can sleep.
            if (exo.isPlaying) main.postDelayed(this, 200)
            else if (exo.playWhenReady || st.loading) main.postDelayed(this, 1000)
        }
    }

    private fun kickPoll() {
        main.removeCallbacks(poll)
        main.post(poll)
    }

    /**
     * False while no screen of the app is on show. Then the picture is not fetched or drawn, only the sound,
     * like a music app. It saves a lot of battery and data. The picture comes back when you open the app.
     */
    fun setSeen(seen: Boolean) {
        val p = exo.trackSelectionParameters
        if (p.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO) == !seen) return
        exo.trackSelectionParameters = p.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !seen).build()
    }

    /** Keeps the current second, wherever the app is: reader open, reader closed, or the queue moving on. */
    fun savePosition() {
        val s = _state.value
        val id = s.videoId ?: return
        if (s.positionSec > 1) onPosition?.invoke(id, s.positionSec)
    }

    // ---------- loading ----------

    fun load(id: String, title: String, author: String, startSec: Double, force: Boolean = false) {
        val cur = _state.value
        if (!force && cur.videoId == id && cur.error == null && (cur.loading || exo.mediaItemCount > 0)) {
            _state.update { it.copy(title = title, author = author) }
            return
        }
        begin(id, title, author, startSec, force || settings().autoPlay)
    }

    /**
     * The lesson that plays from the network was just saved on the phone: go on from the saved copy,
     * at the same second. A made transcript fits that copy, and it needs no network.
     */
    fun moveToSaved(id: String) {
        val s = _state.value
        if (s.videoId != id || s.via == "saved" || s.loading || s.error != null) return
        begin(id, s.title, s.author, exo.currentPosition / 1000.0, exo.playWhenReady)
    }

    fun retry() {
        val s = _state.value
        val id = s.videoId ?: return
        begin(id, s.title, s.author, s.positionSec, true)
    }

    private fun begin(id: String, title: String, author: String, startSec: Double, autoplay: Boolean) {
        savePosition()
        job?.cancel()
        queue?.cancel()
        exo.stop()
        exo.clearMediaItems()
        current = null
        _state.value = PlayerState(videoId = id, title = title, author = author, positionSec = startSec, loading = true, speed = _state.value.speed)
        main.removeCallbacks(poll)
        main.post(poll)

        // The flow is lazy. The next source is only looked up if the current one fails.
        val q = finder.candidates(id).produceIn(scope)
        queue = q
        job = scope.launch {
            val r = q.receiveCatching()
            val first = r.getOrNull()
            // The real reason first, like "Sign in with Google again" or being away from the server.
            if (first == null) fail(r.exceptionOrNull()?.let { said(it) } ?: "This lesson could not be found. Check that its source is there, then try again.")
            else start(first, startSec, autoplay)
        }
    }

    private fun next(resumeSec: Double, why: String, cause: Throwable? = null) {
        val id = _state.value.videoId ?: return
        val q = queue ?: finder.candidates(id).produceIn(scope).also { queue = it }
        // A paused video stays paused when its source changes.
        val play = exo.playWhenReady
        _state.update { it.copy(loading = true, buffering = false) }
        job?.cancel()
        job = scope.launch {
            val r = q.receiveCatching()
            val n = r.getOrNull()
            if (n == null) fail(r.exceptionOrNull()?.let { said(it) } ?: explain?.invoke(PlaybackFailed(why, cause)) ?: "It would not play ($why). Check that its source is there, then try again.")
            else start(n, resumeSec, play)
        }
    }

    private fun start(s: Streams, startSec: Double, autoplay: Boolean) {
        dropAhead()
        current = s
        val st = _state.value
        val useVideo = st.videoOn && s.videoUrl != null
        exo.setMediaSource(sourceFor(s, st.videoId.orEmpty(), st.title, st.author, useVideo), (startSec * 1000).toLong())
        exo.prepare()
        exo.playWhenReady = autoplay
        _state.update { it.copy(loading = false, error = null, canWatch = s.videoUrl != null || s.via == "saved", via = s.via, videoOn = useVideo) }
    }

    /** One lesson for the player's list. Each has its own connection settings, so two can sit in the list at once. */
    private fun sourceFor(s: Streams, id: String, title: String, author: String, useVideo: Boolean): androidx.media3.exoplayer.source.MediaSource {
        val url = if (useVideo) s.videoUrl!! else s.audioUrl
        val net = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setUserAgent("ObsiLearn")
            .setDefaultRequestProperties(s.headers)
        // Plays files on the phone (content:// and file://) as well as from the network.
        val data = RoutingDataSource.Factory(
            androidx.media3.datasource.DefaultDataSource.Factory(app, net),
            Smb.Factory { u: String -> finder.sourceFor(u) },
        )
        val item = MediaItem.Builder()
            .setUri(url)
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(author)
                    .apply { artworkFor?.invoke(id)?.takeIf { it.startsWith("http") || it.startsWith("file") || it.startsWith("content") }?.let { setArtworkUri(Uri.parse(it)) } }
                    .build(),
            )
            .build()
        return DefaultMediaSourceFactory(data).createMediaSource(item)
    }

    /** Finds what plays next and puts it in the player's list behind this lesson. */
    private fun loadAhead() {
        if (ahead != null || aheadJob?.isActive == true || exo.mediaItemCount != 1) return
        val cur = _state.value.videoId ?: return
        val n = upNext?.invoke(cur) ?: return
        val key = "$cur>${n.id}"
        if (aheadKey == key) return
        aheadKey = key
        aheadJob = scope.launch {
            val s = runCatching { finder.candidates(n.id).firstOrNull() }.getOrNull() ?: return@launch
            // The lesson or the list changed while it was looked up.
            if (_state.value.videoId != cur || exo.mediaItemCount != 1) return@launch
            val useVideo = _state.value.videoOn && s.videoUrl != null
            exo.addMediaSource(sourceFor(s, n.id, n.title, n.author, useVideo))
            ahead = Ahead(n, s, useVideo)
        }
    }

    /** Takes the waiting lesson out of the player's list. */
    private fun dropAhead() {
        aheadJob?.cancel()
        aheadJob = null
        aheadKey = null
        if (ahead != null && exo.mediaItemCount > 1) exo.removeMediaItems(exo.currentMediaItemIndex + 1, exo.mediaItemCount)
        ahead = null
    }

    /** The queue or the course changed. If the waiting lesson is no longer next, it goes, and the right one is found later. */
    fun queueChanged() {
        val cur = _state.value.videoId
        val nextId = cur?.let { upNext?.invoke(it)?.id }
        if (ahead?.next?.id != nextId || (ahead == null && aheadKey != null)) dropAhead()
    }

    private fun said(e: Throwable): String = explain?.invoke(e) ?: e.message ?: "It would not play. Try again."

    /** Every source of a lesson failed while playing. [why] is the player's own code name. */
    class PlaybackFailed(val why: String, cause: Throwable? = null) : Exception("It would not play ($why). Check that its source is there, then try again.", cause)

    private fun fail(message: String) {
        _state.update { it.copy(loading = false, buffering = false, playing = false, error = message) }
    }

    /** Switch between listening and watching without losing the spot. */
    fun setVideo(on: Boolean) {
        val s = current ?: return
        if (on && s.videoUrl == null) {
            // This source has sound only. Look for one with a picture; the sound plays on meanwhile.
            findPicture()
            return
        }
        _state.update { it.copy(videoOn = on) }
        start(s, exo.currentPosition / 1000.0, exo.playWhenReady)
    }

    /**
     * Asks the other sources, one by one, for one with a picture. The first that has one takes over at the same
     * spot. If none has one, playback stays as it was and [PlayerState.noPicture] says so.
     */
    private fun findPicture() {
        val id = _state.value.videoId ?: return
        _state.update { it.copy(videoOn = true, loading = true) }
        job?.cancel()
        job = scope.launch {
            // What is left of this lookup first, then one fresh lookup, since an earlier source may have a picture now.
            val tries = listOfNotNull(queue, finder.candidates(id).produceIn(scope))
            for (q in tries) {
                while (true) {
                    val n = q.receiveCatching().getOrNull() ?: break
                    if (n.videoUrl != null) {
                        queue = q
                        start(n, exo.currentPosition / 1000.0, exo.playWhenReady)
                        return@launch
                    }
                }
            }
            tries.forEach { it.cancel() }
            queue = null
            _state.update { it.copy(videoOn = false, loading = false, noPicture = true) }
        }
    }

    fun connectService(context: Context) {
        if (controllerFuture != null) return
        runCatching {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            controllerFuture = MediaController.Builder(context.applicationContext, token).buildAsync()
        }
    }

    // ---------- controls ----------

    fun play() {
        if (_state.value.ended) exo.seekTo(0)
        exo.play()
    }

    fun pause() = exo.pause()
    fun toggle() = if (exo.isPlaying || exo.playWhenReady) pause() else play()

    fun seekTo(sec: Double) {
        val s = sec.coerceAtLeast(0.0)
        exo.seekTo((s * 1000).toLong())
        _state.update { it.copy(positionSec = s) }
    }

    fun skip(deltaSec: Double) = seekTo(exo.currentPosition / 1000.0 + deltaSec)

    fun setSpeed(speed: Float) = exo.setPlaybackSpeed(speed)

    fun stop() {
        savePosition()
        dropAhead()
        job?.cancel()
        queue?.cancel()
        queue = null
        exo.stop()
        exo.clearMediaItems()
        main.removeCallbacks(poll)
        _state.value = PlayerState(speed = _state.value.speed)
        _locked.value = false
    }

    private companion object {
        /** While playing, the place is written this often. Pause, stop and leaving the app write it too. */
        const val SAVE_EVERY_MS = 45_000L
        /** How long before the end the next lesson is looked up. */
        const val AHEAD_SEC = 45.0
    }
}
