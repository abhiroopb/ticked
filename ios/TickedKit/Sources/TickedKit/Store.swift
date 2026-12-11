import Foundation

/// What `Store.load()` found: the data, and whether an unreadable file had to be set aside to get it.
public struct Loaded: Equatable {
    public var data: AppData
    public var setAside: URL?

    public init(data: AppData, setAside: URL? = nil) {
        self.data = data
        self.setAside = setAside
    }
}

/// Keeps the app's state in one JSON file. Saves write a temp file and move it into place, so a crash mid-save leaves
/// the previous copy whole. A file that cannot be read is set aside, never overwritten.
public final class Store: @unchecked Sendable {
    public let file: URL
    private let lock = NSLock()

    public init(file: URL) { self.file = file }

    public func load() -> Loaded {
        guard FileManager.default.fileExists(atPath: file.path) else { return Loaded(data: AppData()) }
        do {
            let text = try String(contentsOf: file, encoding: .utf8)
            return Loaded(data: try Codec.decode(text))
        } catch {
            let stamp = millis()
            let aside = file.deletingLastPathComponent().appendingPathComponent("\(file.lastPathComponent).unreadable-\(stamp)")
            do {
                try FileManager.default.copyItem(at: file, to: aside)
                return Loaded(data: AppData(), setAside: aside)
            } catch {
                return Loaded(data: AppData(), setAside: file)
            }
        }
    }

    public func save(_ data: AppData) throws {
        lock.lock()
        defer { lock.unlock() }
        try write(file, Codec.encode(data))
    }

    /// Keeps a copy of the current file before a restore replaces everything.
    public func keepBeforeRestore() throws {
        lock.lock()
        defer { lock.unlock() }
        guard FileManager.default.fileExists(atPath: file.path) else { return }
        let text = try String(contentsOf: file, encoding: .utf8)
        try write(file.deletingLastPathComponent().appendingPathComponent("\(file.lastPathComponent).before-restore"), text)
    }

    private func write(_ target: URL, _ text: String) throws {
        try FileManager.default.createDirectory(at: target.deletingLastPathComponent(), withIntermediateDirectories: true)
        try Data(text.utf8).write(to: target, options: .atomic)
    }
}
