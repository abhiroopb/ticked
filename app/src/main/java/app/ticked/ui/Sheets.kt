package app.ticked.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ticked.data.Checklist
import app.ticked.data.ListStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Asks for an optional name and date, then starts the run. Starting is the big button; the fields can stay empty. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartRunSheet(list: Checklist, onDismiss: () -> Unit, onStart: (String, String?) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var date by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val hue = listColor(list.color)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        // The sheet is its own window, so take its focus manager and keyboard here, not the activity's.
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CookieShape()).background(hue), contentAlignment = Alignment.Center) {
                    Icon(listIcon(list.icon), null, tint = onColor(hue), modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Start", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(list.name, style = MaterialTheme.typography.headlineMedium)
                }
            }
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Trip name, if you like") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            if (date == null) {
                FilterChip(
                    selected = false,
                    onClick = { focus.clearFocus(); picking = true },
                    label = { Text("Add a date") },
                    leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null) },
                )
            } else {
                InputChip(
                    selected = true,
                    onClick = { focus.clearFocus(); picking = true },
                    label = { Text(longDate(date!!)) },
                    leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null) },
                    trailingIcon = {
                        Icon(Icons.Rounded.Close, "Remove the date", Modifier.size(18.dp).clickable { date = null })
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { onStart(name, date) },
                colors = ButtonDefaults.buttonColors(containerColor = hue, contentColor = onColor(hue)),
                contentPadding = PaddingValues(vertical = 18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Start ticking", fontSize = 18.sp) }
        }
    }
    if (picking) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = (date?.let { LocalDate.parse(it) } ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    picking = false
                }) { Text("Set date") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(picker) }
    }
}

/**
 * Name, icon, colour and style of a list. With [list] null it creates one. Deleting lives here too, behind a confirm.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ListDetailsSheet(
    list: Checklist?,
    hasEmergency: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, ListStyle) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(list?.name ?: "") }
    var icon by remember { mutableStateOf(list?.icon ?: "luggage") }
    var color by remember { mutableIntStateOf(list?.color ?: 1) }
    var emergency by remember { mutableStateOf(list?.style == ListStyle.EMERGENCY) }
    var confirmDelete by remember { mutableStateOf(false) }
    val hue = listColor(color)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        ) {
            Text(if (list == null) "New list" else "List details", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            Text("Icon", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ListIcons.forEach { (key, vector) ->
                    val on = key == icon
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(if (on) CookieShape() else CircleShape)
                            .background(if (on) hue else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(role = Role.RadioButton) { icon = key }
                            .semantics { contentDescription = key },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(vector, null, tint = if (on) onColor(hue) else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Colour", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ListColors.forEachIndexed { i, c ->
                    val on = i == color
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(c)
                            .then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable(role = Role.RadioButton) { color = i }
                            .semantics { contentDescription = "Colour ${i + 1}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Icon(Icons.Rounded.Check, null, tint = onColor(c), modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Emergency list", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (hasEmergency && !emergency) "Gets the big red button on the home screen, in place of the current one."
                        else "Gets the big red button on the home screen and a black, large-type screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = emergency, onCheckedChange = { emergency = it })
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { onSave(name, icon, color, if (emergency) ListStyle.EMERGENCY else ListStyle.NORMAL) },
                enabled = name.isNotBlank(),
                contentPadding = PaddingValues(vertical = 16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (list == null) "Create and add items" else "Save", fontSize = 17.sp) }
            if (onDelete != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Delete this list", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (confirmDelete && list != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${list.name}?") },
            text = { Text("Its ${list.itemCount} items go with it. Past runs stay in history.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** A one-field dialog for a name: a section title, or an item's text and note. */
@Composable
fun TextDialog(
    title: String,
    initial: String,
    label: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    noteInitial: String? = null,
    allowBlank: Boolean = false,
) {
    var text by remember { mutableStateOf(initial) }
    var note by remember { mutableStateOf(noteInitial ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(label) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (noteInitial != null) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note or link") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text, note) }, enabled = allowBlank || text.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
