package app.ticked.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import app.ticked.AppViewModel
import app.ticked.Screen
import app.ticked.data.AppData
import kotlinx.coroutines.flow.filterNotNull
import java.time.LocalDate

@Composable
fun TickedApp(vm: AppViewModel) {
    val data by vm.data.collectAsState()
    val loaded by vm.loaded.collectAsState()
    val stack by vm.screen.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var pendingRestore by remember { mutableStateOf<AppData?>(null) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportTo(uri)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readBackup(uri) { pendingRestore = it }
    }
    val actions = BackupActions(
        export = { exporter.launch("ticked-backup-${LocalDate.now()}.json") },
        import = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
    )

    // One long-lived collector: clearing the message must not cancel the snackbar that is showing it.
    LaunchedEffect(Unit) {
        vm.message.filterNotNull().collect { m ->
            vm.consumeMessage()
            val undoable = vm.canUndo(m)
            val r = snackbar.showSnackbar(m, actionLabel = if (undoable) "Undo" else null, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.undo(m)
        }
    }

    BackHandler(enabled = stack.size > 1) { vm.back() }

    Box(Modifier.fillMaxSize()) {
        val screen = stack.last()
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                if (targetState is Screen.Home) {
                    (slideInHorizontally(tween(260)) { -it / 5 } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(260)) { it / 3 } + fadeOut(tween(160)))
                } else {
                    (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(220)) + scaleIn(tween(300), initialScale = 0.97f)) togetherWith
                        (slideOutHorizontally(tween(260)) { -it / 5 } + fadeOut(tween(160)))
                }
            },
            label = "screen",
        ) { s ->
            when (s) {
                Screen.Home -> HomeScreen(data, loaded, vm, actions)
                is Screen.RunList -> {
                    val list = data.list(s.listId)
                    if (list == null) LaunchedEffect(Unit) { vm.back() } else RunScreen(list, data.runFor(list.id), vm)
                }
                is Screen.Edit -> {
                    val list = data.list(s.listId)
                    if (list == null) LaunchedEffect(Unit) { vm.back() } else EditScreen(list, data, vm)
                }
                Screen.History -> HistoryScreen(data, vm)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
    }

    pendingRestore?.let { d ->
        val runs = d.history.size
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Text("It holds ${d.lists.size} ${if (d.lists.size == 1) "list" else "lists"} and $runs past ${if (runs == 1) "run" else "runs"}. Everything on this phone now is replaced by it.")
            },
            confirmButton = { TextButton(onClick = { vm.replaceWith(d); pendingRestore = null }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } },
        )
    }
}

class BackupActions(val export: () -> Unit, val import: () -> Unit)
