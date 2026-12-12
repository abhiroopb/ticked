package app.ticked.logic

import app.ticked.data.AppData
import app.ticked.data.Checklist
import app.ticked.data.HistoryEntry
import app.ticked.data.HistoryLimit
import app.ticked.data.Item
import app.ticked.data.ListStyle
import app.ticked.data.Run
import app.ticked.data.Section
import app.ticked.data.progressOf

/**
 * Every change the app makes to its state, as pure functions of [AppData]. The view model applies them and saves; the
 * tests call them directly.
 */
object Ops {

    // ---- runs ----

    /** Starts a run of [listId], or returns the state unchanged when that list already has one. */
    fun startRun(d: AppData, listId: String, name: String, date: String?, now: Long, id: String): AppData {
        if (d.list(listId) == null || d.runFor(listId) != null) return d
        return d.copy(runs = d.runs + Run(id, listId, name.trim(), date, now, emptySet()))
    }

    fun toggle(d: AppData, listId: String, itemId: String): AppData = updateRun(d, listId) { r ->
        r.copy(checked = if (itemId in r.checked) r.checked - itemId else r.checked + itemId)
    }

    fun uncheckAll(d: AppData, listId: String): AppData = updateRun(d, listId) { it.copy(checked = emptySet()) }

    fun discardRun(d: AppData, listId: String): AppData = d.copy(runs = d.runs.filterNot { it.listId == listId })

    /**
     * Files the run in history (newest first, at most [HistoryLimit]) and removes it, so the list starts clean next time.
     */
    fun finishRun(d: AppData, listId: String, now: Long, id: String): AppData {
        val list = d.list(listId) ?: return d
        val run = d.runFor(listId) ?: return d
        val p = progressOf(list, run)
        val entry = HistoryEntry(id, list.id, list.name, list.icon, run.name, run.date, run.startedAt, now, p.done, p.total)
        return d.copy(runs = d.runs - run, history = (listOf(entry) + d.history).take(HistoryLimit))
    }

    fun clearHistory(d: AppData): AppData = d.copy(history = emptyList())

    // ---- lists ----

    /** Adds the starter lists to an empty app. With lists already there it changes nothing, so it never adds a second emergency list. */
    fun addSamples(d: AppData, samples: List<Checklist>): AppData =
        if (d.lists.isNotEmpty()) d else d.copy(lists = samples)

    fun addList(d: AppData, list: Checklist): AppData {
        val lists = if (list.style == ListStyle.EMERGENCY) d.lists.map { it.copy(style = ListStyle.NORMAL) } else d.lists
        return d.copy(lists = lists + list)
    }

    /** Updates name, icon, colour and style. Only one list is the emergency list: setting it clears the others. */
    fun updateListMeta(d: AppData, listId: String, name: String, icon: String, color: Int, style: ListStyle): AppData =
        d.copy(lists = d.lists.map {
            when {
                it.id == listId -> it.copy(name = name.trim().ifEmpty { it.name }, icon = icon, color = color, style = style)
                style == ListStyle.EMERGENCY -> it.copy(style = ListStyle.NORMAL)
                else -> it
            }
        })

    /** Turns "Hide completed" on or off for one list. It stays with the list, so the next run opens the same way. */
    fun setHideCompleted(d: AppData, listId: String, hide: Boolean): AppData = updateList(d, listId) { it.copy(hideCompleted = hide) }

    fun deleteList(d: AppData, listId: String): AppData =
        d.copy(lists = d.lists.filterNot { it.id == listId }, runs = d.runs.filterNot { it.listId == listId })

    fun moveList(d: AppData, listId: String, delta: Int): AppData {
        val i = d.lists.indexOfFirst { it.id == listId }
        val j = i + delta
        if (i < 0 || j !in d.lists.indices) return d
        return d.copy(lists = d.lists.toMutableList().apply { add(j, removeAt(i)) })
    }

    // ---- sections ----

    fun addSection(d: AppData, listId: String, title: String, id: String): AppData = updateList(d, listId) {
        it.copy(sections = it.sections + Section(id, title.trim(), emptyList()))
    }

    fun renameSection(d: AppData, listId: String, sectionId: String, title: String): AppData = updateSection(d, listId, sectionId) {
        it.copy(title = title.trim())
    }

    /** Deletes a section and its items; ticks for those items go with them. */
    fun deleteSection(d: AppData, listId: String, sectionId: String): AppData {
        val gone = d.list(listId)?.sections?.firstOrNull { it.id == sectionId }?.items?.mapTo(HashSet()) { it.id } ?: return d
        val d2 = updateList(d, listId) { l -> l.copy(sections = l.sections.filterNot { it.id == sectionId }) }
        return updateRun(d2, listId) { r -> r.copy(checked = r.checked - gone) }
    }

    fun moveSection(d: AppData, listId: String, sectionId: String, delta: Int): AppData = updateList(d, listId) { l ->
        val i = l.sections.indexOfFirst { it.id == sectionId }
        val j = i + delta
        if (i < 0 || j !in l.sections.indices) l else l.copy(sections = l.sections.toMutableList().apply { add(j, removeAt(i)) })
    }

    // ---- items ----

    /** Adds an item to the end of a section. A blank text adds nothing. */
    fun addItem(d: AppData, listId: String, sectionId: String, text: String, id: String): AppData {
        val t = text.trim()
        if (t.isEmpty()) return d
        return updateSection(d, listId, sectionId) { it.copy(items = it.items + Item(id, t)) }
    }

    fun editItem(d: AppData, listId: String, itemId: String, text: String, note: String): AppData {
        val t = text.trim()
        if (t.isEmpty()) return d
        return updateList(d, listId) { l ->
            l.copy(sections = l.sections.map { s ->
                s.copy(items = s.items.map { if (it.id == itemId) it.copy(text = t, note = note.trim()) else it })
            })
        }
    }

    fun deleteItem(d: AppData, listId: String, itemId: String): AppData {
        val d2 = updateList(d, listId) { l -> l.copy(sections = l.sections.map { s -> s.copy(items = s.items.filterNot { it.id == itemId }) }) }
        return updateRun(d2, listId) { it.copy(checked = it.checked - itemId) }
    }

    /**
     * Moves one item in the editor's flat order of section headers and items. [order] is that flat order after the move,
     * as keys: "s:<sectionId>" for a header and "i:<itemId>" for an item. Each item lands in the section whose header is
     * nearest above it. An order that puts an item above the first header, or drops or adds anything, is refused.
     */
    fun applyOrder(d: AppData, listId: String, order: List<String>): AppData {
        val list = d.list(listId) ?: return d
        val items = list.sections.flatMap { it.items }.associateBy { "i:${it.id}" }
        val sections = list.sections.associateBy { "s:${it.id}" }
        if (order.size != items.size + sections.size || order.toSet() != items.keys + sections.keys) return d
        if (order.firstOrNull()?.startsWith("s:") != true) return d
        val out = ArrayList<Section>()
        for (key in order) {
            val s = sections[key]
            if (s != null) out += s.copy(items = emptyList()) else {
                val last = out.removeAt(out.lastIndex)
                out += last.copy(items = last.items + items.getValue(key))
            }
        }
        return updateList(d, listId) { it.copy(sections = out) }
    }

    // ---- helpers ----

    private fun updateList(d: AppData, listId: String, f: (Checklist) -> Checklist): AppData =
        d.copy(lists = d.lists.map { if (it.id == listId) f(it) else it })

    private fun updateSection(d: AppData, listId: String, sectionId: String, f: (Section) -> Section): AppData =
        updateList(d, listId) { l -> l.copy(sections = l.sections.map { if (it.id == sectionId) f(it) else it }) }

    private fun updateRun(d: AppData, listId: String, f: (Run) -> Run): AppData =
        d.copy(runs = d.runs.map { if (it.listId == listId) f(it) else it })
}
