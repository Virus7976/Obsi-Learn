package app.obsilearn.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.os.Build
import android.util.Rational
import app.obsilearn.ObsiLearnApp
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Picture in picture: leaving the app while a lesson's video plays keeps it in a small window.
 * It is on by default and has a switch in Courses and transcripts settings.
 */
object Pip {
    /** True while the app is the small window. The lesson screen then shows only the picture. */
    val on = MutableStateFlow(false)

    /** True while a lesson screen is on show. Only then does leaving the app make the small window. */
    @Volatile var lessonShowing = false

    /** Called as you leave the app. Makes the small window when a lesson's video is playing. */
    fun maybeEnter(activity: Activity, app: ObsiLearnApp) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!app.learn.value.pictureInPicture || !lessonShowing) return
        val ps = app.player.state.value
        if (!ps.videoOn || !ps.playing) return
        if (!activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val size = app.player.exo.videoSize
        val ratio = if (size.width > 0 && size.height > 0) Rational(size.width, size.height) else Rational(16, 9)
        // Android refuses ratios past 2.39:1 either way.
        val safe = ratio.toFloat().let { if (it > 2.39f || it < 1 / 2.39f) Rational(16, 9) else ratio }
        runCatching { activity.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(safe).build()) }
    }
}
