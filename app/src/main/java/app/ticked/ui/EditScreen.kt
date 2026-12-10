package app.ticked.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ticked.AppViewModel
import app.ticked.data.AppData
import app.ticked.data.Checklist
import app.ticked.data.Item
import app.ticked.data.Section
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private sealed interface EditRow {
    val key: String
    data object Title : EditRow { override val key = "title" }
    data class Head(val s: Section, val index: Int, val count: Int) : EditRow { override val key = "s:" + s.id }
    data class Line(val sectionId: String, val item: Item) : EditRow { override val key = "i:" + item.id }
    data class Adder(val s: Section) : EditRow { override val key = "a:" + s.id }
    data object Footer : EditRow { override val key = "footer" }
}

@Composable
fun EditScreen(list: Checklist, data: AppData, vm: AppViewModel) {
    val haptics = rememberHaptics()
    val hue = listColor(list.color)
    var details by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var renaming by remember { mutableStateOf<Section?>(null) }
    var deletingSection by remember { mutableStateOf<Section?>(null) }
    var addingSection by remember { mutableStateOf(false) }

    val rows = buildList {
        add(EditRow.Title)
        list.sections.forEachIndexed { i, s ->
            add(EditRow.Head(s, i, list.sections.size))
            s.items.forEach { add(EditRow.Line(s.id, it)) }
            add(EditRow.Adder(s))
        }
        add(EditRow.Footer)
    }
    val currentRows by rememberUpdatedState(rows)
    val lazy = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(lazy) { from, to ->
        val keys = currentRows.map { it.key }.toMutableList()
        val a = keys.indexOf(from.key)
        val b = keys.indexOf(to.key)
        if (a < 0 || b < 0) return@rememberReorderableLazyListState
        keys.add(b, keys.removeAt(a))
        vm.applyOrder(list.id, keys.filter { it.startsWith("s:") || it.startsWith("i:") })
        haptics.untick()
    }

    // TalkBack and switch users cannot drag, so each item also offers Move up and Move down.
    fun nudge(key: String, delta: Int) {
        val keys = currentRows.map { it.key }.filter { it.startsWith("s:") || it.startsWith("i:") }.toMutableList()
        val a = keys.indexOf(key)
        val b = a + delta
        if (a < 0 || b < 1 || b >= keys.size) return
        keys.add(b, keys.removeAt(a))
        vm.applyOrder(list.id, keys)
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize().navigationBarsPadding().imePadding(),
        state = lazy,
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        items(rows.size, key = { rows[it].key }) { i ->
            when (val row = rows[i]) {
                EditRow.Title -> ReorderableItem(reorder, row.key, enabled = false) {
                    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Done editing") }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { details = true }) {
                                Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Details")
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 8.dp)) {
                            Box(Modifier.size(48.dp).clip(CookieShape()).background(hue), contentAlignment = Alignment.Center) {
                                Icon(listIcon(list.icon), null, tint = onColor(hue), modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(list.name, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Hold the handle to drag. Tap an item to change it.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                is EditRow.Head -> ReorderableItem(reorder, row.key) {
                    SectionHeadRow(
                        section = row.s,
                        onRename = { renaming = row.s },
                        onMove = { vm.moveSection(list.id, row.s.id, it) },
                        canUp = row.index > 0,
                        canDown = row.index < row.count - 1,
                        onDelete = { if (row.s.items.isEmpty()) vm.deleteSection(list.id, row.s.id) else deletingSection = row.s },
                    )
                }
                is EditRow.Line -> ReorderableItem(reorder, row.key) { dragging ->
                    val lift by animateDpAsState(if (dragging) 10.dp else 0.dp, label = "lift")
                    Surface(
                        color = if (dragging) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.padding(horizontal = 8.dp).shadow(lift, RoundedCornerShape(16.dp)),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {},
                                modifier = Modifier.draggableHandle(onDragStarted = { haptics.press() }, onDragStopped = { haptics.tick() })
                                    .semantics {
                                        customActions = listOf(
                                            CustomAccessibilityAction("Move up") { nudge(row.key, -1); true },
                                            CustomAccessibilityAction("Move down") { nudge(row.key, 1); true },
                                        )
                                    },
                            ) { Icon(Icons.Rounded.DragIndicator, "Drag ${row.item.text}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Column(Modifier.weight(1f).clickable { editing = row.item }.padding(vertical = 10.dp)) {
                                Text(row.item.text, style = MaterialTheme.typography.bodyLarge, fontSize = 17.sp)
                                if (row.item.note.isNotBlank()) {
                                    Text(row.item.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(onClick = { vm.deleteItem(list.id, row.item.id) }) {
                                Icon(Icons.Rounded.Close, "Delete ${row.item.text}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                is EditRow.Adder -> ReorderableItem(reorder, row.key, enabled = false) {
                    AddItemRow(hue) { vm.addItem(list.id, row.s.id, it) }
                }
                EditRow.Footer -> ReorderableItem(reorder, row.key, enabled = false) {
                    OutlinedButton(
                        onClick = { addingSection = true },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                    ) {
                        Icon(Icons.Rounded.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add a group")
                    }
                }
            }
        }
    }
    }

    if (details) {
        ListDetailsSheet(
            list = list,
            hasEmergency = data.emergencyList() != null,
            onDismiss = { details = false },
            onSave = { name, icon, color, style -> details = false; vm.updateListMeta(list.id, name, icon, color, style) },
            onDelete = { details = false; vm.deleteList(list.id) },
        )
    }
    editing?.let { item ->
        TextDialog(
            title = "Change item",
            initial = item.text,
            label = "Item",
            noteInitial = item.note,
            onDismiss = { editing = null },
            onSave = { t, n -> editing = null; vm.editItem(list.id, item.id, t, n) },
        )
    }
    renaming?.let { s ->
        TextDialog(
            title = "Group name",
            initial = s.title,
            label = "Name",
            allowBlank = true,
            onDismiss = { renaming = null },
            onSave = { t, _ -> renaming = null; vm.renameSection(list.id, s.id, t) },
        )
    }
    if (addingSection) {
        TextDialog(
            title = "New group",
            initial = "",
            label = "Name, such as Clothes",
            onDismiss = { addingSection = false },
            onSave = { t, _ -> addingSection = false; vm.addSection(list.id, t) },
        )
    }
    deletingSection?.let { s ->
        AlertDialog(
            onDismissRequest = { deletingSection = null },
            title = { Text("Delete ${s.title.ifBlank { "this group" }}?") },
            text = { Text("Its ${s.items.size} items go with it.") },
            confirmButton = { TextButton(onClick = { deletingSection = null; vm.deleteSection(list.id, s.id) }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingSection = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionHeadRow(
    section: Section,
    onRename: () -> Unit,
    onMove: (Int) -> Unit,
    canUp: Boolean,
    canDown: Boolean,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            section.title.ifBlank { "Untitled group" },
            style = MaterialTheme.typography.titleLarge,
            color = if (section.title.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).clickable(onClick = onRename),
        )
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Group options") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                if (canUp) DropdownMenuItem(text = { Text("Move group up") }, onClick = { menu = false; onMove(-1) })
                if (canDown) DropdownMenuItem(text = { Text("Move group down") }, onClick = { menu = false; onMove(1) })
                DropdownMenuItem(text = { Text("Delete group", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

/** A text field at the end of each group. Done adds the item and keeps the keyboard up for the next one. */
@Composable
private fun AddItemRow(hue: Color, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    TextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text("Add an item") },
        leadingIcon = { Icon(Icons.Rounded.Add, null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) { onAdd(text); text = "" } }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = hue,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = hue,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    )
}
