import Foundation

/// How a list looks when it runs. Emergency lists get the big, high-contrast screen and a home-screen button.
public enum ListStyle: String, Sendable, Hashable {
    case normal
    case emergency
}

public struct Item: Identifiable, Hashable, Sendable {
    public var id: String
    public var text: String
    public var note: String

    public init(id: String, text: String, note: String = "") {
        self.id = id
        self.text = text
        self.note = note
    }
}

/// A group of items inside a list. The title may be empty for a list with one plain group.
public struct ChecklistSection: Identifiable, Hashable, Sendable {
    public var id: String
    public var title: String
    public var items: [Item]

    public init(id: String, title: String, items: [Item]) {
        self.id = id
        self.title = title
        self.items = items
    }
}

/// A saved checklist. `color` indexes the app's list colours. A list keeps its sections in order, and each section
/// keeps its items.
public struct Checklist: Identifiable, Hashable, Sendable {
    public var id: String
    public var name: String
    public var icon: String
    public var color: Int
    public var style: ListStyle
    public var sections: [ChecklistSection]

    public init(id: String, name: String, icon: String, color: Int, style: ListStyle, sections: [ChecklistSection]) {
        self.id = id
        self.name = name
        self.icon = icon
        self.color = color
        self.style = style
        self.sections = sections
    }

    public var itemCount: Int { sections.reduce(0) { $0 + $1.items.count } }

    public func allItemIds() -> Set<String> { Set(sections.flatMap { $0.items.map(\.id) }) }
}

/// A run of a list: one trip, one evacuation, one weekend. It points at its list and stores only what was ticked, so
/// an edit to the list mid-trip shows up in the run straight away and ticks stay where they are. One run per list.
public struct Run: Identifiable, Hashable, Sendable {
    public var id: String
    public var listId: String
    public var name: String
    /// ISO date (yyyy-MM-dd) the person picked, or nil.
    public var date: String?
    /// Milliseconds since 1970, the same clock the Android app writes.
    public var startedAt: Int64
    public var checked: Set<String>

    public init(id: String, listId: String, name: String, date: String?, startedAt: Int64, checked: Set<String>) {
        self.id = id
        self.listId = listId
        self.name = name
        self.date = date
        self.startedAt = startedAt
        self.checked = checked
    }
}

/// A finished run, kept as a short record. The list itself is clean again once its run is finished.
public struct HistoryEntry: Identifiable, Hashable, Sendable {
    public var id: String
    public var listId: String
    public var listName: String
    public var icon: String
    public var name: String
    public var date: String?
    public var startedAt: Int64
    public var finishedAt: Int64
    public var done: Int
    public var total: Int

    public init(
        id: String, listId: String, listName: String, icon: String, name: String, date: String?,
        startedAt: Int64, finishedAt: Int64, done: Int, total: Int
    ) {
        self.id = id
        self.listId = listId
        self.listName = listName
        self.icon = icon
        self.name = name
        self.date = date
        self.startedAt = startedAt
        self.finishedAt = finishedAt
        self.done = done
        self.total = total
    }
}

public struct AppData: Hashable, Sendable {
    public var lists: [Checklist]
    public var runs: [Run]
    public var history: [HistoryEntry]

    public init(lists: [Checklist] = [], runs: [Run] = [], history: [HistoryEntry] = []) {
        self.lists = lists
        self.runs = runs
        self.history = history
    }

    public func list(_ id: String) -> Checklist? { lists.first { $0.id == id } }
    public func runFor(_ listId: String) -> Run? { runs.first { $0.listId == listId } }
    public func emergencyList() -> Checklist? { lists.first { $0.style == .emergency } }
}

/// Ticks that still match an item in the list, and the total, for a progress figure.
public struct RunProgress: Hashable, Sendable {
    public var done: Int
    public var total: Int

    public init(done: Int, total: Int) {
        self.done = done
        self.total = total
    }

    public var fraction: Double { total == 0 ? 0 : Double(done) / Double(total) }
    public var complete: Bool { total > 0 && done >= total }
}

public func progressOf(_ list: Checklist, _ run: Run?) -> RunProgress {
    guard let run else { return RunProgress(done: 0, total: list.itemCount) }
    let ids = list.allItemIds()
    return RunProgress(done: run.checked.filter { ids.contains($0) }.count, total: ids.count)
}

/// Number of list colours the UI offers; `Checklist.color` is kept inside 0 until this.
public let listColorCount = 7

/// Most finished runs kept in history.
public let historyLimit = 30

public func randomId() -> String {
    String(UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased().prefix(12))
}

/// Milliseconds since 1970 for a date, the unit runs and history use.
public func millis(_ date: Date = Date()) -> Int64 { Int64((date.timeIntervalSince1970 * 1000).rounded()) }
