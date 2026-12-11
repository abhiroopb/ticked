import Foundation
import Observation
import TickedKit
import UIKit

/// Holds the app's state and saves every change. Views read `data` and change it only through `apply`, which runs one
/// of the pure `Ops` functions from TickedKit.
@Observable
@MainActor
final class AppModel {
    private(set) var data: AppData
    /// Set when the saved file could not be read and was set aside, so the home screen can say so once.
    var setAsideNotice: String?
    /// A screen to open, set by the Evacuate quick action or a launch argument and cleared by the root view.
    var pendingRoute: Route?
    /// The optional Dropbox backup. Sample data is never uploaded.
    let dropbox: DropboxBackup
    private let store: Store?

    /// With `sampleData` the app shows made-up lists and never touches the saved file. README screenshots use it.
    /// `dropboxPreview` (UI tests) shows the Dropbox option with no app key and never reaches Dropbox.
    init(sampleData: Bool, dropboxPreview: Bool = false) {
        if sampleData {
            store = nil
            data = Samples.screenshotData(now: millis())
            dropbox = DropboxBackup(file: nil, preview: dropboxPreview)
        } else {
            let store = Store(file: AppModel.defaultFile())
            let loaded = store.load()
            self.store = store
            data = loaded.data
            dropbox = DropboxBackup(file: store.file)
            if let aside = loaded.setAside {
                setAsideNotice = "Your saved lists could not be read, so they were set aside as \(aside.lastPathComponent)."
                // A fresh start must never overwrite the good Dropbox copy the person will restore from.
                dropbox.setPaused(true)
            } else if dropbox.available && dropbox.needsReconnect {
                setAsideNotice = "Dropbox backup stopped. Open the More menu, then Dropbox backup, to connect again."
            }
        }
        updateQuickActions()
    }

    func apply(_ change: (AppData) -> AppData) {
        let next = change(data)
        guard next != data else { return }
        data = next
        if (try? store?.save(next)) != nil { dropbox.changed() }
        updateQuickActions()
    }

    /// Replaces everything with a backup file's lists, keeping a copy of the current file first. Returns what to tell
    /// the person.
    func restore(from url: URL) -> String {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        do {
            let text = try String(contentsOf: url, encoding: .utf8)
            let restored = try Codec.decode(text)
            try store?.keepBeforeRestore()
            data = restored
            try store?.save(restored)
            // A restore brings back real lists, so automatic Dropbox backups can carry on.
            dropbox.setPaused(false)
            dropbox.changed()
            updateQuickActions()
            let n = restored.lists.count
            return n == 1 ? "Restored 1 list." : "Restored \(n) lists."
        } catch let error as Codec.NotABackup {
            return error.message
        } catch {
            return "Nothing was restored: \(error.localizedDescription)"
        }
    }

    /// Starts the emergency list's run if it has none, and asks the root view to open it.
    func startEmergency() {
        guard let list = data.emergencyList() else { return }
        apply { Ops.startRun($0, listId: list.id, name: "", date: nil, now: millis(), id: randomId()) }
        pendingRoute = .run(list.id)
    }

    /// Opens a screen of the sample data for a README screenshot.
    func openForScreenshot(_ screen: String) {
        guard data.lists.count >= 2 else { return }
        let weekend = data.lists[1]
        switch screen {
        case "run": pendingRoute = .run(weekend.id)
        case "edit": pendingRoute = .edit(weekend.id)
        case "history": pendingRoute = .history
        case "emergency":
            startEmergency()
            if let list = data.emergencyList() {
                for item in list.sections.flatMap(\.items).prefix(3) {
                    apply { Ops.toggle($0, listId: list.id, itemId: item.id) }
                }
            }
        default: break
        }
    }

    /// The Home Screen quick action (long-press the icon) for the emergency list, when there is one.
    private func updateQuickActions() {
        guard let list = data.emergencyList() else {
            UIApplication.shared.shortcutItems = []
            return
        }
        UIApplication.shared.shortcutItems = [
            UIApplicationShortcutItem(
                type: QuickAction.evacuate, localizedTitle: "Evacuate", localizedSubtitle: list.name,
                icon: UIApplicationShortcutIcon(systemImageName: "flame.fill")
            ),
        ]
    }

    static func defaultFile() -> URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return dir.appendingPathComponent("ticked.json")
    }
}

enum QuickAction {
    static let evacuate = "app.ticked.evacuate"
}
