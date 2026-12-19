package app.obsilearn.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.obsi.core.speech.ReadAloud
import app.obsi.core.ui.ListenSettings
import app.obsi.core.ui.OfflineItem

/** Settings, Read aloud: the voice, speed, and the audio kept for each file you opened. */
@Composable
fun ListenSettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val learn = LocalApp.current
    val engine = remember { ReadAloud.get(ctx) }
    // A private course's files do not show here.
    val videos = learn.library.videos.collectAsState().value.shownLessons()
    val items = remember(videos) {
        videos.filter { it.meta.isFile }.sortedByDescending { maxOf(it.playedAt, it.addedAt) }.map { v ->
            OfflineItem(v.meta.id, v.meta.title, v.meta.course.ifBlank { v.meta.author }) { learn.listenDoc(v.meta.id) }
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            ListenSettings(engine, items, onBack)
        }
    }
}
