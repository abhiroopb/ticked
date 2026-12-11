package app.ticked.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.ticked.AppViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stamp = DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a", Locale.getDefault())

/** Connect, check or stop the Dropbox backup. Only shown in builds that carry a Dropbox app key. */
@Composable
fun DropboxDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val s by vm.dropbox.collectAsState()
    val uri = LocalUriHandler.current
    // Saveable: the person leaves for the browser and comes back, often after the system has recreated the screen.
    var code by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }

    if (s.connected) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Dropbox backup is on") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Ticked saves your lists to Apps › Ticked Backup in your Dropbox a couple of minutes after each change. Offline changes go up when you're back online.")
                    Text(
                        if (s.lastAt > 0) "Last backup: ${Instant.ofEpochMilli(s.lastAt).atZone(ZoneId.systemDefault()).format(stamp)}." else "No backup yet.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (s.paused) {
                        Text(
                            "Automatic backups are paused because Ticked started fresh, so they can't overwrite your last good copy. Restore a backup, or tap Back up now to save what's here.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    s.lastError?.let {
                        Text(
                            if (s.retrying) "The last try didn't work: $it. Ticked tries again by itself." else "The last try didn't work: $it.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    TextButton(onClick = { vm.disconnectDropbox(); onDismiss() }) { Text("Turn off Dropbox backup") }
                }
            },
            confirmButton = { TextButton(onClick = { vm.backupNow(); onDismiss() }) { Text("Back up now") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        )
    } else {
        AlertDialog(
            onDismissRequest = { if (!busy) onDismiss() },
            title = { Text(if (s.needsReconnect) "Connect Dropbox again" else "Back up to Dropbox") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (s.needsReconnect) "Dropbox backup stopped because its sign-in no longer works. Your backups in Dropbox are safe. Connect again to carry on."
                        else "Ticked can keep a copy of your lists in your Dropbox, in Apps › Ticked Backup, a couple of minutes after each change. It can see only that folder. Each phone keeps one file a day, the newest 30.",
                    )
                    Text("1. Open Dropbox, tap Continue if it warns that the app is new, then tap Allow.", style = MaterialTheme.typography.titleSmall)
                    FilledTonalButton(onClick = {
                        problem = runCatching { uri.openUri(vm.dropboxAuthUrl()) }.exceptionOrNull()?.let { "No browser found to open Dropbox." }
                    }) { Text("Open Dropbox") }
                    Text("2. Copy the code Dropbox shows and paste it here.", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.trim(); problem = null },
                        label = { Text("Code from Dropbox") },
                        singleLine = true,
                        enabled = s.started && !busy,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = s.started && code.isNotBlank() && !busy, onClick = {
                    busy = true
                    problem = null
                    vm.connectDropbox(code) { err ->
                        busy = false
                        if (err == null) { code = ""; onDismiss() } else problem = err
                    }
                }) { Text(if (busy) "Connecting…" else "Connect") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
        )
    }
}
