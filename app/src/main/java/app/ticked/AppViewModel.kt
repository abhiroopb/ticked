package app.ticked

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.ticked.data.AppData
import app.ticked.data.Checklist
import app.ticked.data.Codec
import app.ticked.data.ListStyle
import app.ticked.data.Samples
import app.ticked.data.Section
import app.ticked.data.Store
import app.ticked.data.randomId
import app.ticked.logic.Ops
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Which screen shows. Kept here so it survives rotation; a cold start opens Home. */
sealed interface Screen {
    data object Home : Screen
    data class RunList(val listId: String) : Screen
    data class Edit(val listId: String) : Screen
    data object History : Screen
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val store = storeFor(app)

    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _stack = MutableStateFlow<List<Screen>>(listOf(Screen.Home))
    val screen: StateFlow<List<Screen>> = _stack.asStateFlow()

    /** One-line messages for the snackbar, consumed by the UI. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var pendingEmergency = false

    init {
        viewModelScope.launch {
            val got = withContext(Dispatchers.IO) { store.load() }
            _data.value = got.data
            _loaded.value = true
            if (got.setAside != null) _message.value = "Your saved lists could not be read, so Ticked started fresh. Restore a backup to bring them back."
            if (pendingEmergency) openEmergency()
        }
    }

    private fun change(f: (AppData) -> AppData) {
        var after: AppData? = null
        _data.update { before -> f(before).also { after = it } }
        val snapshot = after ?: return
        // Saves run on a process-wide queue, so they finish even if this screen's view model is cleared, and two view
        // models (the Evacuate shortcut restarts the task) never write the same file at once.
        saveScope.launch { store.save(snapshot) }
    }

    fun consumeMessage() { _message.value = null }

    // ---- navigation ----

    fun open(s: Screen) = _stack.update { it + s }
    fun back(): Boolean {
        if (_stack.value.size <= 1) return false
        _stack.update { it.dropLast(1) }
        return true
    }
    private fun home() = _stack.update { listOf(Screen.Home) }

    /** The launcher shortcut and the home button: start or resume the emergency list's run, with no questions. */
    fun openEmergency() {
        if (!_loaded.value) { pendingEmergency = true; return }
        pendingEmergency = false
        val list = _data.value.emergencyList()
        if (list == null) {
            home()
            _message.value = "No emergency list yet. Open a list's Details and turn on Emergency list."
            return
        }
        change { Ops.startRun(it, list.id, "", null, System.currentTimeMillis(), randomId()) }
        _stack.value = listOf(Screen.Home, Screen.RunList(list.id))
    }

    // ---- runs ----

    fun startRun(listId: String, name: String, date: String?) {
        change { Ops.startRun(it, listId, name, date, System.currentTimeMillis(), randomId()) }
        open(Screen.RunList(listId))
    }
    fun toggle(listId: String, itemId: String) = change { Ops.toggle(it, listId, itemId) }
    fun uncheckAll(listId: String) = change { Ops.uncheckAll(it, listId) }
    fun discardRun(listId: String) { change { Ops.discardRun(it, listId) }; home() }
    fun finishRun(listId: String) { change { Ops.finishRun(it, listId, System.currentTimeMillis(), randomId()) }; home() }
    fun clearHistory() = change { Ops.clearHistory(it) }

    // ---- editing ----

    fun newList(name: String, icon: String, color: Int, style: ListStyle) {
        val id = randomId()
        change { Ops.addList(it, Checklist(id, name.trim().ifEmpty { "New list" }, icon, color, style, listOf(Section(randomId(), "", emptyList())))) }
        open(Screen.Edit(id))
    }
    fun loadSamples() = change { Ops.addSamples(it, Samples.lists()) }
    fun updateListMeta(listId: String, name: String, icon: String, color: Int, style: ListStyle) =
        change { Ops.updateListMeta(it, listId, name, icon, color, style) }
    fun deleteList(listId: String) { change { Ops.deleteList(it, listId) }; home() }
    fun moveList(listId: String, delta: Int) = change { Ops.moveList(it, listId, delta) }
    fun addSection(listId: String, title: String) = change { Ops.addSection(it, listId, title, randomId()) }
    fun renameSection(listId: String, sectionId: String, title: String) = change { Ops.renameSection(it, listId, sectionId, title) }
    fun deleteSection(listId: String, sectionId: String) = change { Ops.deleteSection(it, listId, sectionId) }
    fun moveSection(listId: String, sectionId: String, delta: Int) = change { Ops.moveSection(it, listId, sectionId, delta) }
    fun addItem(listId: String, sectionId: String, text: String) = change { Ops.addItem(it, listId, sectionId, text, randomId()) }
    fun editItem(listId: String, itemId: String, text: String, note: String) = change { Ops.editItem(it, listId, itemId, text, note) }
    fun deleteItem(listId: String, itemId: String) {
        val before = _data.value
        val text = before.list(listId)?.sections?.flatMap { it.items }?.find { it.id == itemId }?.text ?: return
        change { Ops.deleteItem(it, listId, itemId) }
        val m = "Deleted \u201c$text\u201d."
        undo = m to before
        _message.value = m
    }

    /** The last delete, kept so its snackbar can offer Undo. Cleared by any later undo. */
    private var undo: Pair<String, AppData>? = null
    fun canUndo(message: String) = undo?.first == message
    fun undo(message: String) {
        val (m, before) = undo ?: return
        if (m != message) return
        undo = null
        change { before }
    }
    fun applyOrder(listId: String, order: List<String>) = change { Ops.applyOrder(it, listId, order) }

    // ---- backup ----

    fun exportTo(uri: Uri) {
        val text = Codec.encode(_data.value)
        viewModelScope.launch {
            _message.value = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
                    val d = _data.value
                    "Backup saved: ${d.lists.size} lists, ${d.history.size} past runs."
                } catch (e: Exception) {
                    "Backup not saved: ${e.message ?: "the file could not be written"}."
                }
            }
        }
    }

    /** Reads a backup and hands it to [onRead] for the person to confirm; nothing changes until [replaceWith]. */
    fun readBackup(uri: Uri, onRead: (AppData) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                    Codec.decode(text)
                }
            }
            result.onSuccess(onRead).onFailure {
                _message.value = (it as? Codec.NotABackup)?.message ?: "That file could not be read."
            }
        }
    }

    fun replaceWith(d: AppData) {
        saveScope.launch { runCatching { store.keepBeforeRestore() } }
        change { d }
        home()
        _message.value = "Restored ${d.lists.size} lists."
    }

    companion object {
        private var shared: Store? = null
        private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

        @Synchronized
        private fun storeFor(app: Application): Store =
            shared ?: Store(File(app.filesDir, "ticked.json")).also { shared = it }
    }
}
