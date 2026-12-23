package app.obsilearn.ui

import app.obsi.core.obsidian.ObsiFolder

import app.obsilearn.data.PhoneSpeech
import app.obsi.core.ai.Ai
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.obsi.core.ui.VaultNotesPage
import app.obsi.core.obsidian.VaultNotes
import app.obsilearn.data.LearnSettings
import app.obsilearn.data.LearnGoal
import app.obsilearn.data.Transcriber
import app.obsi.core.ui.ConfirmStep
import app.obsi.core.ui.ListRow
import app.obsi.core.ui.MenuChip
import app.obsi.core.ui.MenuChoice
import app.obsi.core.ui.RoundIconButton
import app.obsi.core.ui.RowAction
import app.obsi.core.ui.Section
import app.obsi.core.ui.SmoothSheet
import app.obsi.core.ui.Space
import app.obsi.core.ui.TextStep
import app.obsi.core.ui.glanceCount
import app.obsi.core.ui.groupGap
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
internal fun SwitchLine(title: String, about: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            about?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}

/** The course notes ObsiLearn keeps in your vault: one per course. */
@Composable
fun VaultNotesScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val l by app.learn.state.collectAsState()
    val data by app.courses.state.collectAsState()
    val byId = data.courses.associateBy { it.id }
    VaultNotesPage(
        onBack = onBack,
        title = "Vault notes",
        folder = app.notesFolder(),
        idKey = "obsilearn",
        describe = { n -> if (n.type == "obsilearn-progress") byId[n.id]?.let { "Progress of ${it.title}" } ?: "Progress of a course you removed" else null },
    ) {
        Text(
            "One note per course, nothing more. Transcripts stay in the app. Highlights go to your vault only when you save them.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchLine("Course notes", "Keep each course's progress in your vault, so it syncs.", l.progressNotes) { v -> app.learn.update { it.copy(progressNotes = v) } }
        NotesFolderField()
        SwitchLine(
            "Keep out of search",
            "Adds the folder to Obsidian's Excluded files. The notes stay in the file list.",
            l.hideFromSearch,
        ) { v ->
            val ok = VaultNotes.setExcluded(ctx, app.settings.value, app.notesFolder(), v)
            if (ok) app.learn.update { it.copy(hideFromSearch = v) }
            else android.widget.Toast.makeText(ctx, "Could not change Obsidian's settings. Is the vault folder picked?", android.widget.Toast.LENGTH_LONG).show()
        }
        Text(
            "In search you can also leave them out with -tag:#obsilearn. In Bases, filter on type is not obsilearn-progress.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** ObsiLearn's own settings: transcripts, offline copies, and the pages for sources and vault notes. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LearnSettingsScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val l by app.learn.state.collectAsState()
    val model by app.transcriber.modelProgress.collectAsState()
    val saved by app.offline.saved.collectAsState()
    val data by app.courses.state.collectAsState()
    val scheme = MaterialTheme.colorScheme
    var confirmRemove by remember { mutableStateOf(false) }
    var editLanguage by remember { mutableStateOf(false) }
    fun set(block: (LearnSettings) -> LearnSettings) = app.learn.update(block)
    @Composable fun Toggle(on: Boolean, change: (Boolean) -> Unit) = androidx.compose.material3.Switch(checked = on, onCheckedChange = change)
    // The digest is a notification: turning it on asks for the right to post one (Android 13 and up), as the
    // reader does the first time a lesson opens. Said no: the phone's settings have it from then on.
    val notifyCtx = LocalContext.current
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun setDigest(on: Boolean) {
        set { it.copy(episodeDigest = on) }
        if (on && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(notifyCtx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.gutter, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
            Text("Courses and transcripts", Modifier.padding(start = Space.l), style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 40.dp)) {
            Section("Your courses") {
                ListRow("Sources", value = glanceCount(data.sources.size), onClick = nav.openSources)
                ListRow("Vault notes", value = if (l.progressNotes) "On" else "Off", onClick = nav.openVaultNotes)
            }
            Section("Playing") {
                ListRow("Go on to the next lesson", "A reading lesson waits for you to open it.", onClick = { set { it.copy(autoNext = !it.autoNext) } }) {
                    Toggle(l.autoNext) { v -> set { it.copy(autoNext = v) } }
                }
                ListRow("Start a little back", "After a break, a lesson goes back a few seconds so you know where you were.", onClick = { set { it.copy(pickUpBack = !it.pickUpBack) } }) {
                    Toggle(l.pickUpBack) { v -> set { it.copy(pickUpBack = v) } }
                }
                ListRow("Small window when you leave", "A video goes on in a small window over other apps.", onClick = { set { it.copy(pictureInPicture = !it.pictureInPicture) } }) {
                    Toggle(l.pictureInPicture) { v -> set { it.copy(pictureInPicture = v) } }
                }
                ListRow("Daily goal", if (l.goalMinutes > 0) "A ring on Home's Stats row fills as you learn. Hold it for your streak." else "Minutes a day you mean to learn. Off for now.") {
                    MenuChip(
                        listOf(MenuChoice("0", "Off")) + LearnGoal.CHOICES.map { MenuChoice(it.toString(), "$it min") },
                        l.goalMinutes.toString(),
                        { v -> set { it.copy(goalMinutes = v.toIntOrNull() ?: 0) } },
                    )
                }
            }
            Section("Podcasts") {
                ListRow(
                    "New episodes once a day",
                    if (l.episodeDigest) "One notification at ${"%02d".format(l.digestHour)}:00 with what came out since the last one." else "One notification a day, never one per episode.",
                    onClick = { setDigest(!l.episodeDigest) },
                ) {
                    Toggle(l.episodeDigest) { v -> setDigest(v) }
                }
                if (l.episodeDigest) ListRow("Comes at") {
                    MenuChip(
                        listOf(7, 9, 12, 15, 18, 20, 22).map { MenuChoice(it.toString(), "%02d:00".format(it)) },
                        l.digestHour.toString(),
                        { v -> set { it.copy(digestHour = v.toIntOrNull() ?: 18) } },
                    )
                }
            }

            val aiNow by remember { Ai.store(app) }.state.collectAsState()
            val cloud = if (l.engineChosen) l.engine == "cloud" else aiNow.speech != null
            val ctx = LocalContext.current
            Section("Transcripts", footer = "For lessons with no subtitle file. " + if (cloud) "Fast and very exact. You pay the service." else "Free, offline and private. Slower than a service.") {
                ListRow("Made") {
                    MenuChip(
                        listOf(MenuChoice("phone", "On this phone"), MenuChoice("cloud", "With your key")),
                        if (cloud) "cloud" else "phone",
                        { v -> set { it.copy(engine = v, engineChosen = true) } },
                    )
                }
                if (!cloud) {
                    val best = remember { PhoneSpeech.suggest(ctx) }
                    val now = PhoneSpeech.pick(ctx, l.phoneModel)
                    ListRow(
                        "Speech model",
                        now.about + (if (now == best) " Suits this phone." else "") + " " +
                            (if (app.transcriber.modelReady(now)) "It is on the phone." else "Fetched the first time you make a transcript."),
                    ) {
                        MenuChip(
                            PhoneSpeech.Model.entries.map { MenuChoice(it.key, "${it.title}, ${it.mb} MB") },
                            now.key,
                            { v -> set { it.copy(phoneModel = v) } },
                        )
                    }
                    model?.let { p ->
                        Box(Modifier.fillMaxWidth().groupGap().padding(horizontal = Space.l, vertical = Space.m)) {
                            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    val sp = aiNow.speech
                    ListRow(
                        if (sp != null) "Uses ${sp.title}" else "No service set up",
                        if (sp != null) "${sp.speechModel}, from Settings › AI service." else "Add an OpenRouter, Groq or OpenAI key in Settings › AI service, then pick it under Transcripts.",
                        titleColor = if (sp != null) androidx.compose.ui.graphics.Color.Unspecified else scheme.error,
                    )
                    ListRow("Language", value = l.language.ifBlank { "Found by itself" }, onClick = { editLanguage = true }) {
                        if (l.language.isNotBlank()) RowAction("Auto", { set { it.copy(language = "") } })
                    }
                }
                // Hidden until a text model works, like every AI part of the app.
                val textAi by Ai.usable.collectAsState()
                if (textAi) ListRow("Clean up with AI", "Fixes misheard words, stops and capitals. Sends only the text, not the sound.", onClick = { set { it.copy(cleanUp = !it.cleanUp) } }) {
                    Toggle(l.cleanUp) { v -> set { it.copy(cleanUp = v) } }
                }
            }

            val mb = app.offline.totalMb()
            val size = if (mb < 1) "under 1 MB" else "%.0f MB".format(mb)
            Section("Offline") {
                ListRow("On this phone", value = if (saved.isEmpty()) "None" else "${saved.size} · $size")
                ListRow("Wi-Fi only", "Saving lessons and getting the speech model never use mobile data.", onClick = { set { it.copy(wifiOnly = !it.wifiOnly) } }) {
                    Toggle(l.wifiOnly) { v -> set { it.copy(wifiOnly = v) } }
                }
                ListRow("Save the next lessons", "On Wi-Fi, the two lessons after the one playing are saved too.", onClick = { set { it.copy(saveAhead = !it.saveAhead) } }) {
                    Toggle(l.saveAhead) { v -> set { it.copy(saveAhead = v) } }
                }
                ListRow("Clear watched lessons", "Lessons done over a week ago come off the phone. Undo puts them back.", onClick = { val v = !l.tidySaves; set { it.copy(tidySaves = v) }; if (v) app.tidyWatched() }) {
                    Toggle(l.tidySaves) { v -> set { it.copy(tidySaves = v) }; if (v) app.tidyWatched() }
                }
                if (saved.isNotEmpty()) ListRow("Remove all offline copies", titleColor = scheme.error, onClick = { confirmRemove = true })
            }
        }
    }
    if (confirmRemove) {
        val n = saved.size
        val size = app.offline.totalMb().let { if (it < 1) "under 1 MB" else "%.0f MB".format(it) }
        SmoothSheet(onDismissRequest = { confirmRemove = false }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            ConfirmStep(
                "Remove all offline copies?",
                "${if (n == 1) "1 lesson" else "$n lessons"}, $size, leave this phone. They play from their source again, and you can save them again.",
                yesLabel = "Remove ${if (n == 1) "1 lesson" else "$n lessons"}",
                onBack = { confirmRemove = false },
            ) {
                saved.keys.toList().forEach { app.offline.remove(it) }
                confirmRemove = false
            }
        }
    }
    if (editLanguage) {
        SmoothSheet(onDismissRequest = { editLanguage = false }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            TextStep("Language", l.language, placeholder = "A code, like en or de", onBack = { editLanguage = false }) { v ->
                set { it.copy(language = v.trim().lowercase()) }; editLanguage = false
            }
        }
    }
}
