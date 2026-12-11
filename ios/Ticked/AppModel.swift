import Foundation
import Observation
import TickedKit

/// Holds the app's state and saves every change. Views read `data` and change it only through `apply`, which runs one
/// of the pure `Ops` functions from TickedKit.
@Observable
@MainActor
final class AppModel {
    private(set) var data: AppData
    /// Set when the saved file could not be read and was set aside, so the home screen can say so once.
    var setAsideNotice: String?
    private let store: Store?

    /// With `sampleData` the app shows made-up lists and never touches the saved file. README screenshots use it.
    init(sampleData: Bool) {
        if sampleData {
            store = nil
            data = Samples.screenshotData(now: millis())
        } else {
            let store = Store(file: AppModel.defaultFile())
            let loaded = store.load()
            self.store = store
            data = loaded.data
            if let aside = loaded.setAside {
                setAsideNotice = "Your saved lists could not be read, so they were set aside as \(aside.lastPathComponent)."
            }
        }
    }

    func apply(_ change: (AppData) -> AppData) {
        let next = change(data)
        guard next != data else { return }
        data = next
        try? store?.save(next)
    }

    static func defaultFile() -> URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return dir.appendingPathComponent("ticked.json")
    }
}
