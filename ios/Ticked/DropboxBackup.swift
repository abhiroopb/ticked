import BackgroundTasks
import Foundation
import Observation
import Security
import TickedKit
import UIKit

/// Optional backup to the person's own Dropbox, the same as Android's. The Dropbox app is an App folder app, so Ticked
/// can reach only `Dropbox/Apps/Ticked Backup/` and nothing else in their Dropbox. Off until they connect it.
///
/// Sign-in is PKCE with no redirect and no app secret: `authorizeURL()` gives the dropbox.com page, they tap Allow, and
/// the code Dropbox shows goes back through `connect(code:)`. The refresh token lives in the Keychain, readable only on
/// this device after its first unlock, so it never moves to another device or into an iCloud backup.
///
/// An upload goes up two minutes after the last change, or straight away when Ticked leaves the screen. iOS gives an app
/// little time in the background, so a change that could not go up (no connection, Dropbox busy) waits for the next
/// background refresh iOS allows, or for the next time Ticked opens.
///
/// Builds without an app key (`TICKED_DROPBOX_APP_KEY` in the build settings) have no Dropbox option at all.
@Observable
@MainActor
final class DropboxBackup {
    static let backgroundTaskId = "app.ticked.dropbox-backup"
    private static let maxTries = 8

    /// False in builds with no Dropbox app key: the menu then has no Dropbox option.
    let available: Bool
    /// UI tests only: the option shows with no key, and nothing ever reaches Dropbox.
    let preview: Bool
    private let appKey: String
    private let file: URL?
    private let defaults: UserDefaults

    private(set) var connected = false
    private(set) var started = false
    private(set) var lastAt: Date?
    private(set) var lastError: String?
    /// True when the last error is one Ticked retries by itself.
    private(set) var retrying = false
    private(set) var needsReconnect = false
    /// Set when Ticked started fresh because its saved lists could not be read: automatic uploads wait, so that empty
    /// state never overwrites the good backup the person will restore from. Cleared by a restore or Back up now.
    private(set) var paused = false
    private(set) var uploading = false

    private var debounce: Task<Void, Never>?

    /// `file` is the saved lists file, or nil for sample data, which is never uploaded.
    init(file: URL?, preview: Bool = false, defaults: UserDefaults = .standard) {
        let key = (Bundle.main.object(forInfoDictionaryKey: "TickedDropboxAppKey") as? String ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        // A Dropbox app key is lower-case letters and digits. Anything else (an unset build setting) means no key.
        let valid = !key.isEmpty && key.allSatisfy { ($0.isLowercase || $0.isNumber) && $0.isASCII }
        appKey = valid ? key : ""
        self.preview = preview
        self.file = file
        self.defaults = defaults
        available = (valid && file != nil) || preview
        refresh()
    }

    // MARK: status

    private enum Key {
        static let verifier = "dropbox.pkceVerifier"
        static let lastAt = "dropbox.lastUploadAt"
        static let lastError = "dropbox.lastError"
        static let retrying = "dropbox.lastErrorRetrying"
        static let needsReconnect = "dropbox.needsReconnect"
        static let paused = "dropbox.pausedAfterReset"
        static let pending = "dropbox.pending"
        static let attempts = "dropbox.attempts"
    }

    private func refresh() {
        guard available, !preview else { return }
        connected = Keychain.read() != nil
        started = defaults.string(forKey: Key.verifier) != nil
        let at = defaults.double(forKey: Key.lastAt)
        lastAt = at > 0 ? Date(timeIntervalSince1970: at) : nil
        lastError = defaults.string(forKey: Key.lastError)
        retrying = defaults.bool(forKey: Key.retrying)
        needsReconnect = defaults.bool(forKey: Key.needsReconnect)
        paused = defaults.bool(forKey: Key.paused)
    }

    private var pending: Bool {
        get { defaults.bool(forKey: Key.pending) }
        set { defaults.set(newValue, forKey: Key.pending) }
    }

    func setPaused(_ value: Bool) {
        guard available, !preview else { return }
        defaults.set(value, forKey: Key.paused)
        refresh()
    }

    private func record(_ failure: BackupFailure) {
        defaults.set(failure.message, forKey: Key.lastError)
        defaults.set(failure.retry, forKey: Key.retrying)
        refresh()
    }

    private func clearErrors() {
        for key in [Key.lastError, Key.retrying, Key.needsReconnect, Key.attempts] { defaults.removeObject(forKey: key) }
    }

    // MARK: sign-in

    /// The dropbox.com page. Reuses a pending verifier, so a code from an earlier tap of Open Dropbox still works.
    func authorizeURL() -> URL? {
        guard available, !preview else { return nil }
        let verifier: String
        if let saved = defaults.string(forKey: Key.verifier) {
            verifier = saved
        } else {
            var bytes = [UInt8](repeating: 0, count: 48)
            guard SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes) == errSecSuccess else { return nil }
            verifier = Pkce.verifier(bytes)
            defaults.set(verifier, forKey: Key.verifier)
        }
        refresh()
        return URL(string: Pkce.authorizeURL(appKey: appKey, challenge: Pkce.challenge(verifier)))
    }

    /// Returns nil on success, or what to tell the person.
    func connect(code: String) async -> String? {
        guard let verifier = defaults.string(forKey: Key.verifier) else { return "Tap Open Dropbox first." }
        do {
            let reply = try await postForm("https://api.dropboxapi.com/oauth2/token", [
                "code": code.trimmingCharacters(in: .whitespacesAndNewlines), "grant_type": "authorization_code",
                "code_verifier": verifier, "client_id": appKey,
            ])
            guard let refreshToken = reply["refresh_token"] as? String, !refreshToken.isEmpty else {
                return "Dropbox gave no sign-in token. Tap Connect again."
            }
            guard Keychain.write(refreshToken) else { return "The sign-in could not be saved on this device. Tap Connect again." }
            defaults.removeObject(forKey: Key.verifier)
            clearErrors()
            refresh()
            pending = true
            Task { await self.run(manual: false) }
            return nil
        } catch let e as CallFailed {
            if e.status == 400 { return "Dropbox didn't accept that code. Tap Open Dropbox, tap Allow again and paste the new code." }
            if e.status == nil { return "No connection. Check you're online and tap Connect again." }
            return "That didn't work (\(e.failure.message)). Tap Connect again."
        } catch {
            return "That didn't work. Tap Connect again."
        }
    }

    /// Forgets the sign-in on this device first, then (best effort) tells Dropbox to drop it too.
    func disconnect() async {
        debounce?.cancel()
        let refreshToken = Keychain.read()
        Keychain.delete()
        for key in [Key.verifier, Key.lastAt, Key.pending] { defaults.removeObject(forKey: key) }
        clearErrors()
        refresh()
        if let refreshToken, let token = try? await accessToken(refreshToken) {
            _ = try? await call("https://api.dropboxapi.com/2/auth/token/revoke", token: token, contentType: "application/json", body: Data("null".utf8))
        }
    }

    /// The stored sign-in stopped working: forget it, so the sheet asks to connect again.
    private func markSignInLost() {
        Keychain.delete()
        defaults.set(true, forKey: Key.needsReconnect)
        defaults.set("Dropbox needs connecting again", forKey: Key.lastError)
        defaults.set(false, forKey: Key.retrying)
        refresh()
    }

    // MARK: uploads

    /// Called after every saved change. Does nothing unless Dropbox backup is connected.
    func changed() {
        guard available, !preview, connected else { return }
        pending = true
        schedule(after: 120)
    }

    /// Back up now: goes up straight away, also while automatic uploads are paused.
    func backupNow() {
        guard available, !preview, connected else { return }
        pending = true
        debounce?.cancel()
        Task { await run(manual: true) }
    }

    /// Ticked came back on screen: send anything still waiting.
    func resumed() {
        guard available, !preview, connected, pending, !paused else { return }
        schedule(after: 5)
    }

    /// Ticked is leaving the screen: send what is waiting now, in the short time iOS allows, and ask iOS for a
    /// background refresh if it is still waiting after that.
    func leaving() {
        guard available, !preview, connected, pending, !paused else { return }
        debounce?.cancel()
        let grant = BackgroundGrant()
        grant.id = UIApplication.shared.beginBackgroundTask(withName: "Dropbox backup") { grant.end() }
        Task {
            await run(manual: false)
            if pending { requestBackgroundRefresh(after: 15 * 60) }
            grant.end()
        }
    }

    /// A background refresh from iOS. Returns whether nothing is left waiting.
    func backgroundRefresh() async -> Bool {
        refresh()
        guard available, !preview, connected, pending, !paused else { return true }
        await run(manual: false)
        if pending { requestBackgroundRefresh(after: backupRetryDelay(attempt: defaults.integer(forKey: Key.attempts))) }
        return !pending
    }

    private func schedule(after seconds: Double) {
        debounce?.cancel()
        debounce = Task {
            try? await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
            if Task.isCancelled { return }
            await run(manual: false)
        }
    }

    private func requestBackgroundRefresh(after seconds: Double) {
        let request = BGAppRefreshTaskRequest(identifier: Self.backgroundTaskId)
        request.earliestBeginDate = Date(timeIntervalSinceNow: seconds)
        try? BGTaskScheduler.shared.submit(request)
    }

    private func run(manual: Bool) async {
        guard available, !preview, connected, !uploading else { return }
        if paused && !manual { return }
        guard let file, let data = try? Data(contentsOf: file) else {
            pending = false
            return
        }
        // Never upload something that is not a readable backup; the last good copy stays in Dropbox.
        guard (try? Codec.decode(String(decoding: data, as: UTF8.self))) != nil else {
            record(BackupFailure("The lists on this device could not be read, so nothing was uploaded", retry: false))
            pending = false
            return
        }
        uploading = true
        defer { uploading = false }
        let name = BackupPlan.fileName(date: Date(), model: Self.deviceModel())
        do {
            guard let refreshToken = Keychain.read() else { throw CallFailed(status: 401) }
            let token = try await accessToken(refreshToken)
            let arg = #"{"path": "/\#(name)", "mode": "overwrite", "autorename": false, "mute": true}"#
            _ = try await call(
                "https://content.dropboxapi.com/2/files/upload", token: token, contentType: "application/octet-stream",
                body: data, headers: ["Dropbox-API-Arg": arg]
            )
            pending = false
            defaults.set(Date().timeIntervalSince1970, forKey: Key.lastAt)
            clearErrors()
            if manual { defaults.set(false, forKey: Key.paused) }
            refresh()
            if let device = BackupPlan.deviceOf(name) { try? await prune(token: token, device: device) }
        } catch let e as CallFailed {
            let f = e.failure
            let attempts = defaults.integer(forKey: Key.attempts) + 1
            if f.signInLost {
                markSignInLost()
            } else if f.retry && attempts < Self.maxTries {
                defaults.set(attempts, forKey: Key.attempts)
                record(f)
                schedule(after: backupRetryDelay(attempt: attempts))
            } else {
                var stopped = f
                stopped.retry = false
                record(stopped)
                pending = false
            }
        } catch {
            record(BackupFailure("Upload failed", retry: false))
            pending = false
        }
    }

    private func prune(token: String, device: String) async throws {
        var names: [String] = []
        var page = try await call("https://api.dropboxapi.com/2/files/list_folder", token: token, contentType: "application/json", body: Data(#"{"path": ""}"#.utf8))
        while true {
            for entry in page["entries"] as? [[String: Any]] ?? [] {
                if let name = entry["name"] as? String { names.append(name) }
            }
            guard page["has_more"] as? Bool == true, let cursor = page["cursor"] as? String else { break }
            let body = try JSONSerialization.data(withJSONObject: ["cursor": cursor])
            page = try await call("https://api.dropboxapi.com/2/files/list_folder/continue", token: token, contentType: "application/json", body: body)
        }
        for old in BackupPlan.toPrune(names, device: device) {
            let body = try JSONSerialization.data(withJSONObject: ["path": "/\(old)"])
            _ = try? await call("https://api.dropboxapi.com/2/files/delete_v2", token: token, contentType: "application/json", body: body)
        }
    }

    private func accessToken(_ refreshToken: String) async throws -> String {
        let reply: [String: Any]
        do {
            reply = try await postForm("https://api.dropboxapi.com/oauth2/token", [
                "grant_type": "refresh_token", "refresh_token": refreshToken, "client_id": appKey,
            ])
        } catch let e as CallFailed where !e.failure.retry {
            // invalid_grant (400) or 401: access was removed in Dropbox, or the token expired. Retrying won't help.
            throw CallFailed(status: 401)
        }
        guard let token = reply["access_token"] as? String, !token.isEmpty else { throw CallFailed(status: 500) }
        return token
    }

    // MARK: HTTP

    /// A Dropbox call that failed. `status` is nil when no reply came back at all.
    struct CallFailed: Error {
        let status: Int?
        let failure: BackupFailure

        init(status: Int?, body: String = "") {
            self.status = status
            failure = BackupFailure.classify(status: status, body: body)
        }
    }

    private func postForm(_ url: String, _ form: [String: String]) async throws -> [String: Any] {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        let body = form.map { k, v in
            "\(k.addingPercentEncoding(withAllowedCharacters: allowed) ?? k)=\(v.addingPercentEncoding(withAllowedCharacters: allowed) ?? v)"
        }.joined(separator: "&")
        return try await call(url, token: nil, contentType: "application/x-www-form-urlencoded", body: Data(body.utf8))
    }

    private func call(_ url: String, token: String?, contentType: String, body: Data, headers: [String: String] = [:]) async throws -> [String: Any] {
        var request = URLRequest(url: URL(string: url)!, timeoutInterval: 60)
        request.httpMethod = "POST"
        request.setValue(contentType, forHTTPHeaderField: "Content-Type")
        if let token { request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        for (k, v) in headers { request.setValue(v, forHTTPHeaderField: k) }
        request.httpBody = body
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await URLSession.shared.data(for: request)
        } catch {
            throw CallFailed(status: nil)
        }
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        // Dropbox error bodies name the error (for example path/insufficient_space), never a token.
        guard (200..<300).contains(status) else { throw CallFailed(status: status, body: String(decoding: data, as: UTF8.self)) }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
    }

    /// "iPhone17,2", the hardware model, which names the backup file. The simulator reports the device it pretends to be.
    static func deviceModel() -> String {
        if let simulated = ProcessInfo.processInfo.environment["SIMULATOR_MODEL_IDENTIFIER"] { return simulated }
        var info = utsname()
        uname(&info)
        return withUnsafeBytes(of: &info.machine) { raw in
            String(decoding: raw.prefix(while: { $0 != 0 }), as: UTF8.self)
        }
    }
}

/// The extra time iOS gives while Ticked leaves the screen, ended once, by whichever comes first: the upload finishing or
/// iOS running out of patience.
private final class BackgroundGrant: @unchecked Sendable {
    var id = UIBackgroundTaskIdentifier.invalid

    /// Both callers run on the main thread: iOS calls the expiry handler there, and the upload task is main-actor.
    func end() {
        MainActor.assumeIsolated {
            guard id != .invalid else { return }
            UIApplication.shared.endBackgroundTask(id)
            id = .invalid
        }
    }
}

/// The Dropbox refresh token, as one Keychain item that stays on this device.
private enum Keychain {
    private static let base: [String: Any] = [
        kSecClass as String: kSecClassGenericPassword,
        kSecAttrService as String: "app.ticked.dropbox",
        kSecAttrAccount as String: "refresh-token",
    ]

    static func read() -> String? {
        var query = base
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var out: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &out) == errSecSuccess, let data = out as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    static func write(_ value: String) -> Bool {
        delete()
        var item = base
        item[kSecValueData as String] = Data(value.utf8)
        item[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        return SecItemAdd(item as CFDictionary, nil) == errSecSuccess
    }

    static func delete() {
        SecItemDelete(base as CFDictionary)
    }
}
