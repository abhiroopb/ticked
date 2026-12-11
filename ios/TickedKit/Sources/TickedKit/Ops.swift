import Foundation

/// Every change the app makes to its state, as pure functions of `AppData`. The app's store applies them and saves;
/// the tests call them directly. Each function returns the state unchanged when the change does not apply.
public enum Ops {

    // MARK: - runs

    /// Starts a run of `listId`, or returns the state unchanged when that list already has one.
    public static func startRun(_ d: AppData, listId: String, name: String, date: String?, now: Int64, id: String) -> AppData {
        guard d.list(listId) != nil, d.runFor(listId) == nil else { return d }
        var out = d
        out.runs.append(Run(id: id, listId: listId, name: name.trimmed, date: date, startedAt: now, checked: []))
        return out
    }

    public static func toggle(_ d: AppData, listId: String, itemId: String) -> AppData {
        updateRun(d, listId) { r in
            if r.checked.contains(itemId) { r.checked.remove(itemId) } else { r.checked.insert(itemId) }
        }
    }

    public static func uncheckAll(_ d: AppData, listId: String) -> AppData {
        updateRun(d, listId) { $0.checked = [] }
    }

    public static func discardRun(_ d: AppData, listId: String) -> AppData {
        var out = d
        out.runs.removeAll { $0.listId == listId }
        return out
    }

    /// Files the run in history (newest first, at most `historyLimit`) and removes it, so the list starts clean.
    public static func finishRun(_ d: AppData, listId: String, now: Int64, id: String) -> AppData {
        guard let list = d.list(listId), let run = d.runFor(listId) else { return d }
        let p = progressOf(list, run)
        let entry = HistoryEntry(
            id: id, listId: list.id, listName: list.name, icon: list.icon, name: run.name, date: run.date,
            startedAt: run.startedAt, finishedAt: now, done: p.done, total: p.total
        )
        var out = d
        out.runs.removeAll { $0.id == run.id }
        out.history = Array(([entry] + d.history).prefix(historyLimit))
        return out
    }

    public static func clearHistory(_ d: AppData) -> AppData {
        var out = d
        out.history = []
        return out
    }

    // MARK: - lists

    /// Adds the starter lists to an empty app. With lists already there it changes nothing, so it never adds a second
    /// emergency list.
    public static func addSamples(_ d: AppData, _ samples: [Checklist]) -> AppData {
        guard d.lists.isEmpty else { return d }
        var out = d
        out.lists = samples
        return out
    }

    public static func addList(_ d: AppData, _ list: Checklist) -> AppData {
        var out = d
        if list.style == .emergency {
            out.lists = out.lists.map { var l = $0; l.style = .normal; return l }
        }
        out.lists.append(list)
        return out
    }

    /// Updates name, icon, colour and style. Only one list is the emergency list: setting it clears the others.
    public static func updateListMeta(
        _ d: AppData, listId: String, name: String, icon: String, color: Int, style: ListStyle
    ) -> AppData {
        var out = d
        out.lists = d.lists.map { l in
            var l = l
            if l.id == listId {
                if !name.trimmed.isEmpty { l.name = name.trimmed }
                l.icon = icon
                l.color = color
                l.style = style
            } else if style == .emergency {
                l.style = .normal
            }
            return l
        }
        return out
    }

    public static func deleteList(_ d: AppData, listId: String) -> AppData {
        var out = d
        out.lists.removeAll { $0.id == listId }
        out.runs.removeAll { $0.listId == listId }
        return out
    }

    public static func moveList(_ d: AppData, listId: String, delta: Int) -> AppData {
        guard let i = d.lists.firstIndex(where: { $0.id == listId }) else { return d }
        let j = i + delta
        guard d.lists.indices.contains(j) else { return d }
        var out = d
        out.lists.insert(out.lists.remove(at: i), at: j)
        return out
    }

    // MARK: - sections

    public static func addSection(_ d: AppData, listId: String, title: String, id: String) -> AppData {
        updateList(d, listId) { $0.sections.append(ChecklistSection(id: id, title: title.trimmed, items: [])) }
    }

    public static func renameSection(_ d: AppData, listId: String, sectionId: String, title: String) -> AppData {
        updateSection(d, listId, sectionId) { $0.title = title.trimmed }
    }

    /// Deletes a section and its items; ticks for those items go with them.
    public static func deleteSection(_ d: AppData, listId: String, sectionId: String) -> AppData {
        guard let section = d.list(listId)?.sections.first(where: { $0.id == sectionId }) else { return d }
        let gone = Set(section.items.map(\.id))
        let d2 = updateList(d, listId) { $0.sections.removeAll { $0.id == sectionId } }
        return updateRun(d2, listId) { $0.checked.subtract(gone) }
    }

    public static func moveSection(_ d: AppData, listId: String, sectionId: String, delta: Int) -> AppData {
        updateList(d, listId) { l in
            guard let i = l.sections.firstIndex(where: { $0.id == sectionId }) else { return }
            let j = i + delta
            guard l.sections.indices.contains(j) else { return }
            l.sections.insert(l.sections.remove(at: i), at: j)
        }
    }

    // MARK: - items

    /// Adds an item to the end of a section. A blank text adds nothing.
    public static func addItem(_ d: AppData, listId: String, sectionId: String, text: String, id: String) -> AppData {
        let t = text.trimmed
        guard !t.isEmpty else { return d }
        return updateSection(d, listId, sectionId) { $0.items.append(Item(id: id, text: t)) }
    }

    public static func editItem(_ d: AppData, listId: String, itemId: String, text: String, note: String) -> AppData {
        let t = text.trimmed
        guard !t.isEmpty else { return d }
        return updateList(d, listId) { l in
            for s in l.sections.indices {
                for i in l.sections[s].items.indices where l.sections[s].items[i].id == itemId {
                    l.sections[s].items[i].text = t
                    l.sections[s].items[i].note = note.trimmed
                }
            }
        }
    }

    public static func deleteItem(_ d: AppData, listId: String, itemId: String) -> AppData {
        let d2 = updateList(d, listId) { l in
            for s in l.sections.indices { l.sections[s].items.removeAll { $0.id == itemId } }
        }
        return updateRun(d2, listId) { $0.checked.remove(itemId) }
    }

    /// Moves items in the editor's flat order of section headers and items. `order` is that flat order after the move,
    /// as keys: "s:<sectionId>" for a header and "i:<itemId>" for an item. Each item lands in the section whose header is
    /// nearest above it. An order that puts an item above the first header, or drops or adds anything, is refused.
    public static func applyOrder(_ d: AppData, listId: String, order: [String]) -> AppData {
        guard let list = d.list(listId) else { return d }
        var items: [String: Item] = [:]
        for item in list.sections.flatMap(\.items) { items["i:\(item.id)"] = item }
        var sections: [String: ChecklistSection] = [:]
        for s in list.sections { sections["s:\(s.id)"] = s }
        let expected = Set(items.keys).union(sections.keys)
        guard order.count == items.count + sections.count, Set(order) == expected else { return d }
        guard order.first?.hasPrefix("s:") == true else { return d }
        var out: [ChecklistSection] = []
        for key in order {
            if var s = sections[key] {
                s.items = []
                out.append(s)
            } else if let item = items[key] {
                out[out.count - 1].items.append(item)
            }
        }
        return updateList(d, listId) { $0.sections = out }
    }

    /// The editor's flat order for a list, the input `applyOrder` expects after a move.
    public static func flatOrder(_ list: Checklist) -> [String] {
        list.sections.flatMap { s in ["s:\(s.id)"] + s.items.map { "i:\($0.id)" } }
    }

    // MARK: - helpers

    private static func updateList(_ d: AppData, _ listId: String, _ f: (inout Checklist) -> Void) -> AppData {
        var out = d
        for i in out.lists.indices where out.lists[i].id == listId { f(&out.lists[i]) }
        return out
    }

    private static func updateSection(
        _ d: AppData, _ listId: String, _ sectionId: String, _ f: (inout ChecklistSection) -> Void
    ) -> AppData {
        updateList(d, listId) { l in
            for i in l.sections.indices where l.sections[i].id == sectionId { f(&l.sections[i]) }
        }
    }

    private static func updateRun(_ d: AppData, _ listId: String, _ f: (inout Run) -> Void) -> AppData {
        var out = d
        for i in out.runs.indices where out.runs[i].listId == listId { f(&out.runs[i]) }
        return out
    }
}

extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}
