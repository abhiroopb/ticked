package app.ticked.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ticked.AppViewModel
import app.ticked.Screen
import app.ticked.data.AppData
import app.ticked.data.Checklist
import app.ticked.data.HistoryEntry
import app.ticked.data.progressOf

@Composable
fun HomeScreen(data: AppData, loaded: Boolean, vm: AppViewModel, backup: BackupActions) {
    var starting by remember { mutableStateOf<Checklist?>(null) }
    var creating by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var dropbox by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val emergency = data.emergencyList()
    val others = data.lists.filter { it.id != emergency?.id }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (data.lists.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { creating = true },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text("New list") },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.navigationBarsPadding(),
                )
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "top") {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mark(size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Ticked", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Back up to a file") }, enabled = loaded, onClick = { menu = false; backup.export() })
                            DropdownMenuItem(text = { Text("Restore from a file") }, enabled = loaded, onClick = { menu = false; backup.import() })
                            if (vm.dropboxAvailable) {
                                DropdownMenuItem(text = { Text("Dropbox backup") }, enabled = loaded, onClick = { menu = false; dropbox = true })
                            }
                            if (emergency != null) {
                                DropdownMenuItem(text = { Text("Edit the emergency list") }, onClick = { menu = false; vm.open(Screen.Edit(emergency.id)) })
                            }
                            if (data.history.isNotEmpty()) {
                                DropdownMenuItem(text = { Text("All past runs") }, onClick = { menu = false; vm.open(Screen.History) })
                            }
                        }
                    }
                }
            }
            if (emergency != null) {
                item(key = "evac") {
                    EmergencyButton(emergency, data) { haptics.press(); vm.openEmergency() }
                }
            }
            if (loaded && data.lists.isEmpty()) {
                item(key = "empty") { EmptyState(onNew = { creating = true }, onRestore = backup.import, onSamples = vm::loadSamples) }
            }
            if (others.isNotEmpty()) {
                item(key = "lists-h") {
                    Text("Your lists", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp, bottom = 2.dp))
                }
            }
            items(others, key = { "l:" + it.id }) { list ->
                ListCard(
                    list = list,
                    data = data,
                    modifier = Modifier.animateItem(),
                    onOpen = {
                        if (data.runFor(list.id) != null) vm.open(Screen.RunList(list.id)) else starting = list
                    },
                    onEdit = { vm.open(Screen.Edit(list.id)) },
                    onMove = { vm.moveList(list.id, it) },
                )
            }
            if (data.history.isNotEmpty()) {
                item(key = "hist-h") {
                    Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Done lately", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        if (data.history.size > 4) TextButton(onClick = { vm.open(Screen.History) }) { Text("See all ${data.history.size}") }
                    }
                }
                items(data.history.take(4), key = { "h:" + it.id }) { HistoryRow(it, Modifier.animateItem()) }
            }
        }
    }

    if (dropbox) DropboxDialog(vm) { dropbox = false }
    starting?.let { list ->
        StartRunSheet(list, onDismiss = { starting = null }) { name, date ->
            starting = null
            vm.startRun(list.id, name, date)
        }
    }
    if (creating) {
        ListDetailsSheet(
            list = null,
            hasEmergency = emergency != null,
            onDismiss = { creating = false },
            onSave = { name, icon, color, style -> creating = false; vm.newList(name, icon, color, style) },
        )
    }
}

@Composable
private fun EmergencyButton(list: Checklist, data: AppData, onClick: () -> Unit) {
    val run = data.runFor(list.id)
    val p = progressOf(list, run)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    Surface(
        color = Alarm,
        contentColor = Color.White,
        shape = RoundedCornerShape(32.dp),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(32.dp))
            .clickable(interactionSource = src, indication = null, role = Role.Button, onClickLabel = "Start the evacuation plan", onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(CookieShape()).background(Color.White), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = Alarm, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text("Evacuate", style = MaterialTheme.typography.displaySmall, color = Color.White)
                Text(
                    if (run != null) "In progress · ${p.done} of ${p.total} done" else "${list.name} · ${p.total} steps",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(36.dp))
        }
    }
}

@Composable
private fun ListCard(
    list: Checklist,
    data: AppData,
    modifier: Modifier,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
) {
    val run = data.runFor(list.id)
    val p = progressOf(list, run)
    val hue = listColor(list.color)
    var menu by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    Surface(
        color = if (run != null) hue.copy(alpha = 0.14f) else cardColor(),
        shape = RoundedCornerShape(28.dp),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(28.dp))
            .clickable(interactionSource = src, indication = null, role = Role.Button, onClick = onOpen),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                if (run != null) {
                    ProgressRing(p.fraction, hue, hue.copy(alpha = 0.22f), Modifier.size(60.dp), stroke = 5.dp)
                    Box(Modifier.size(42.dp).clip(CircleShape).background(hue), contentAlignment = Alignment.Center) {
                        Icon(listIcon(list.icon), null, tint = onColor(hue), modifier = Modifier.size(24.dp))
                    }
                } else {
                    Box(Modifier.size(56.dp).clip(CookieShape()).background(hue), contentAlignment = Alignment.Center) {
                        Icon(listIcon(list.icon), null, tint = onColor(hue), modifier = Modifier.size(28.dp))
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(list.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = when {
                    run != null -> listOfNotNull(run.name.ifBlank { null }, run.date?.let { shortDate(it) }, "${p.done} of ${p.total}").joinToString(" · ")
                    else -> "${p.total} items" + if (list.sections.size > 1) " · ${list.sections.size} groups" else ""
                }
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (run != null) {
                Button(onClick = onOpen, colors = ButtonDefaults.buttonColors(containerColor = hue, contentColor = onColor(hue))) { Text("Resume") }
            } else {
                FilledTonalButton(
                    onClick = onOpen,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = hue.copy(alpha = 0.2f), contentColor = MaterialTheme.colorScheme.onSurface),
                ) { Text("Start") }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More for ${list.name}") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit list") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Move up") }, leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) }, onClick = { menu = false; onMove(-1) })
                    DropdownMenuItem(text = { Text("Move down") }, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) }, onClick = { menu = false; onMove(1) })
                }
            }
        }
    }
}

@Composable
fun HistoryRow(h: HistoryEntry, modifier: Modifier = Modifier) {
    val full = h.total > 0 && h.done >= h.total
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CookieShape()).background(if (full) Lime else MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(listIcon(h.icon), null, tint = Ink, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(h.name.ifBlank { h.listName }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val bits = listOfNotNull(if (h.name.isNotBlank()) h.listName else null, shortDate(h.date ?: isoDay(h.finishedAt)), duration(h.finishedAt - h.startedAt))
            Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            "${h.done}/${h.total}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (full) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyState(onNew: () -> Unit, onRestore: () -> Unit, onSamples: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Box(Modifier.size(96.dp).clip(CookieShape()).background(Lime), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, null, tint = Ink, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("Lists you use again and again", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Start a list for a trip, tick things off, and it resets for next time. Restore a backup to bring your lists over.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onNew, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)) { Text("New list", fontSize = 16.sp) }
            OutlinedButton(onClick = onRestore, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)) { Text("Restore a backup", fontSize = 16.sp) }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onSamples, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 12.dp)) {
            Text("Try the sample lists", fontSize = 16.sp)
        }
    }
}

@Composable
fun HistoryScreen(data: AppData, vm: AppViewModel) {
    var confirm by remember { mutableStateOf(false) }
    Scaffold(contentWindowInsets = WindowInsets(0)) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 48.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    Text("Past runs", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    if (data.history.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text("Clear") }
                }
            }
            if (data.history.isEmpty()) item { Text("Finished runs show up here.", style = MaterialTheme.typography.bodyLarge) }
            items(data.history, key = { it.id }) { HistoryRow(it) }
        }
    }
    if (confirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Clear past runs?") },
            text = { Text("Your lists stay. Only the record of finished runs is removed.") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.clearHistory(); vm.back() }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
