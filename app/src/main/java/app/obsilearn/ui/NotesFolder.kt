package app.obsilearn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.obsi.core.obsidian.ObsiFolder
import app.obsi.core.obsidian.VaultNotes
import app.obsi.core.data.OmniKind
import app.obsi.core.ui.OmniSheet

/**
 * The folder the course notes go in. A tap opens the vault's folders in a search, like Obsidian's
 * quick switcher; a name that is not there yet can be made from the same box.
 */
@Composable
fun NotesFolderField(label: String = "Folder") {
    val app = LocalApp.current
    val vault = VaultNotes.vaultName(app.settings.value)
    var picking by remember { mutableStateOf(false) }
    val folder = app.notesFolder()
    Surface(
        onClick = { picking = true },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.Folder, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(folder, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    if (picking) {
        LaunchedEffect(vault) { if (vault.isNotBlank()) app.vaults.refresh(vault) }
        OmniSheet(
            vault = vault,
            title = "Choose a folder",
            kinds = setOf(OmniKind.Folder, OmniKind.Create),
            startWith = "",
            onPick = { item ->
                val v = item.value.trim().trim('/')
                if (v.isNotBlank()) app.learn.update { it.copy(notesFolder = v.takeIf { f -> f != ObsiFolder.of(app.settings.value) }.orEmpty()) }
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}
