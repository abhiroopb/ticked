import Foundation

/// The one JSON shape the app saves to its own file and writes as a backup. It is the same shape the Android app
/// writes, so a backup moves between Android and iOS. Reading is lenient (missing fields take defaults, missing ids are
/// made up) and refuses only a file that is not a Ticked backup at all.
public enum Codec {
    public static let format = "ticked-backup"
    public static let version = 1

    public struct NotABackup: Error, Equatable, CustomStringConvertible {
        public let message: String
        public var description: String { message }
    }

    public static func encode(_ data: AppData) -> String {
        let root: [String: Any] = [
            "format": format,
            "version": version,
            "lists": data.lists.map(listJson),
            "runs": data.runs.map(runJson),
            "history": data.history.map(historyJson),
        ]
        let bytes = (try? JSONSerialization.data(
            withJSONObject: root, options: [.prettyPrinted, .sortedKeys, .withoutEscapingSlashes]
        )) ?? Data("{}".utf8)
        return String(decoding: bytes, as: UTF8.self)
    }

    public static func decode(_ text: String, newId: () -> String = randomId) throws -> AppData {
        guard let parsed = try? JSONSerialization.jsonObject(with: Data(text.utf8)),
              let root = parsed as? [String: Any]
        else { throw NotABackup(message: "This file is not a Ticked backup.") }
        guard str(root, "format") == format, let rawLists = root["lists"] as? [Any] else {
            throw NotABackup(message: "This file is not a Ticked backup.")
        }
        if (int(root["version"]) ?? 1) > version {
            throw NotABackup(message: "This backup is from a newer version of Ticked.")
        }

        var seen = Set<String>()
        func uid(_ raw: String) -> String {
            var id = raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? newId() : raw
            while !seen.insert(id).inserted { id = newId() }
            return id
        }

        var emergencySeen = false
        var lists: [Checklist] = []
        for l in objects(rawLists) {
            let id = uid(str(l, "id"))
            let name = str(l, "name").isBlank ? "Untitled list" : str(l, "name")
            let icon = str(l, "icon").isBlank ? "checklist" : str(l, "icon")
            let color = floorMod(int(l["color"]) ?? 0, listColorCount)
            // Only one list can be the emergency list; later ones become normal lists.
            var style = ListStyle.normal
            if str(l, "style") == "emergency" && !emergencySeen {
                style = .emergency
                emergencySeen = true
            }
            var sections: [ChecklistSection] = []
            for s in objects(l["sections"]) {
                let sid = uid(str(s, "id"))
                let title = str(s, "title")
                var items: [Item] = []
                for i in objects(s["items"]) {
                    let text = str(i, "text").trimmingCharacters(in: .whitespacesAndNewlines)
                    if text.isEmpty { continue }
                    items.append(Item(id: uid(str(i, "id")), text: text,
                                      note: str(i, "note").trimmingCharacters(in: .whitespacesAndNewlines)))
                }
                sections.append(ChecklistSection(id: sid, title: title, items: items))
            }
            lists.append(Checklist(id: id, name: name, icon: icon, color: color, style: style, sections: sections))
        }
        if lists.isEmpty && !rawLists.isEmpty {
            throw NotABackup(message: "This backup has no lists Ticked can read.")
        }

        let listIds = Set(lists.map(\.id))
        var runs: [Run] = []
        var runLists = Set<String>()
        for r in objects(root["runs"]) {
            let listId = str(r, "listId")
            guard listIds.contains(listId) else { continue }
            let run = Run(
                id: uid(str(r, "id")), listId: listId, name: str(r, "name"), date: dateValue(str(r, "date")),
                startedAt: int64(r["startedAt"]) ?? 0, checked: Set(strings(r["checked"]))
            )
            if runLists.insert(listId).inserted { runs.append(run) }
        }

        var history: [HistoryEntry] = []
        for h in objects(root["history"]) {
            history.append(HistoryEntry(
                id: uid(str(h, "id")), listId: str(h, "listId"), listName: str(h, "listName"),
                icon: str(h, "icon").isBlank ? "checklist" : str(h, "icon"), name: str(h, "name"),
                date: dateValue(str(h, "date")), startedAt: int64(h["startedAt"]) ?? 0,
                finishedAt: int64(h["finishedAt"]) ?? 0, done: int(h["done"]) ?? 0, total: int(h["total"]) ?? 0
            ))
        }
        return AppData(lists: lists, runs: runs, history: Array(history.prefix(historyLimit)))
    }

    // MARK: - writing

    private static func listJson(_ l: Checklist) -> [String: Any] {
        [
            "id": l.id, "name": l.name, "icon": l.icon, "color": l.color,
            "style": l.style == .emergency ? "emergency" : "normal",
            "sections": l.sections.map { s -> [String: Any] in
                [
                    "id": s.id, "title": s.title,
                    "items": s.items.map { i -> [String: Any] in
                        var o: [String: Any] = ["id": i.id, "text": i.text]
                        if !i.note.isEmpty { o["note"] = i.note }
                        return o
                    },
                ]
            },
        ]
    }

    private static func runJson(_ r: Run) -> [String: Any] {
        var o: [String: Any] = [
            "id": r.id, "listId": r.listId, "name": r.name, "startedAt": r.startedAt, "checked": r.checked.sorted(),
        ]
        if let date = r.date { o["date"] = date }
        return o
    }

    private static func historyJson(_ h: HistoryEntry) -> [String: Any] {
        var o: [String: Any] = [
            "id": h.id, "listId": h.listId, "listName": h.listName, "icon": h.icon, "name": h.name,
            "startedAt": h.startedAt, "finishedAt": h.finishedAt, "done": h.done, "total": h.total,
        ]
        if let date = h.date { o["date"] = date }
        return o
    }

    // MARK: - lenient reading

    /// A JSON null or a missing key reads as "". Numbers read as their text, like Android's optString.
    private static func str(_ o: [String: Any], _ key: String) -> String {
        switch o[key] {
        case let s as String: return s
        case let i as Int: return String(i)
        case let b as Bool: return b ? "true" : "false"
        case let d as Double: return String(d)
        default: return ""
        }
    }

    private static func int64(_ v: Any?) -> Int64? {
        switch v {
        case let i as Int: return Int64(i)
        case let i as Int64: return i
        case let b as Bool: return b ? 1 : 0
        case let d as Double: return d.isFinite && abs(d) < 9.2e18 ? Int64(d) : nil
        case let s as String: return Int64(s.trimmingCharacters(in: .whitespaces))
        default: return nil
        }
    }

    private static func int(_ v: Any?) -> Int? { int64(v).map { Int(truncatingIfNeeded: $0) } }

    private static func objects(_ v: Any?) -> [[String: Any]] { (v as? [Any])?.compactMap { $0 as? [String: Any] } ?? [] }

    private static func strings(_ v: Any?) -> [String] {
        ((v as? [Any]) ?? []).compactMap { e -> String? in
            if let s = e as? String { return s.isEmpty ? nil : s }
            if let i = e as? Int { return String(i) }
            return nil
        }
    }

    private static func dateValue(_ s: String) -> String? { s.isBlank || s == "null" ? nil : s }

    private static func floorMod(_ a: Int, _ n: Int) -> Int { ((a % n) + n) % n }
}

extension String {
    var isBlank: Bool { trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
}
