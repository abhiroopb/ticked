import Foundation

/// The parts of the Dropbox backup with no UIKit or network in them, so they test on Linux too. They match the Android
/// app's `BackupPlan`, `Pkce` and `Failures`, so both apps name and prune their files the same way.
///
/// One file per device per day, `ticked-backup-2026-12-10-iphone17-2.json`, overwritten through the day so it always
/// holds that day's latest lists. Each device keeps its own newest `keep` files, so a phone that uploads every day never
/// pushes out a tablet's last backup.
public enum BackupPlan {
    public static let prefix = "ticked-backup-"
    public static let keep = 30

    /// `ticked-backup-<yyyy-MM-dd>-<device>.json` for the day `date` falls on in `calendar`.
    public static func fileName(date: Date, model: String, calendar: Calendar = .current) -> String {
        let c = calendar.dateComponents([.year, .month, .day], from: date)
        let day = String(format: "%04d-%02d-%02d", c.year ?? 1970, c.month ?? 1, c.day ?? 1)
        return "\(prefix)\(day)-\(slug(model)).json"
    }

    /// "iPhone17,2" → "iphone17-2". Only ASCII letters, digits and single dashes survive.
    public static func slug(_ text: String) -> String {
        var out = ""
        var dash = false
        for ch in text.lowercased() {
            if let a = ch.asciiValue, (a >= 97 && a <= 122) || (a >= 48 && a <= 57) {
                if dash && !out.isEmpty { out.append("-") }
                out.append(ch)
                dash = false
            } else {
                dash = true
            }
        }
        var cut = String(out.prefix(40))
        while cut.hasSuffix("-") { cut.removeLast() }
        return cut.isEmpty ? "device" : cut
    }

    /// The device part of a backup name this app made, or nil for any other file.
    public static func deviceOf(_ name: String) -> String? {
        guard name.hasPrefix(prefix), name.hasSuffix(".json") else { return nil }
        let middle = name.dropFirst(prefix.count).dropLast(".json".count)
        // yyyy-MM-dd- then the device.
        guard middle.count > 11 else { return nil }
        let day = middle.prefix(10)
        let rest = middle.dropFirst(10)
        let digits = day.enumerated().allSatisfy { i, ch in
            (i == 4 || i == 7) ? ch == "-" : ch.isASCII && ch.isNumber
        }
        guard digits, rest.first == "-" else { return nil }
        let device = rest.dropFirst()
        let allowed = device.allSatisfy { ch in
            guard let a = ch.asciiValue else { return false }
            return (a >= 97 && a <= 122) || (a >= 48 && a <= 57) || ch == "-"
        }
        return allowed && !device.isEmpty ? String(device) : nil
    }

    /// This device's backup files to delete so only its newest `keep` stay. Other devices' files, and files this app
    /// did not name, are never listed.
    public static func toPrune(_ names: [String], device: String, keep: Int = BackupPlan.keep) -> [String] {
        Array(names.filter { deviceOf($0) == device }.sorted(by: >).dropFirst(keep))
    }
}

/// OAuth PKCE (RFC 7636) with the S256 method, the way Dropbox wants it for apps that keep no secret.
public enum Pkce {
    public static func verifier(_ random: [UInt8]) -> String { base64URL(random) }

    public static func challenge(_ verifier: String) -> String { base64URL(SHA256.hash(Array(verifier.utf8))) }

    /// The dropbox.com page where the person taps Allow. With no redirect, Dropbox then shows a code to paste back.
    public static func authorizeURL(appKey: String, challenge: String) -> String {
        "https://www.dropbox.com/oauth2/authorize?client_id=\(appKey)&response_type=code&token_access_type=offline"
            + "&code_challenge=\(challenge)&code_challenge_method=S256"
    }

    static func base64URL(_ bytes: [UInt8]) -> String {
        Data(bytes).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }
}

/// What a failed Dropbox call means for the person and for the retry.
public struct BackupFailure: Equatable, Error {
    public var message: String
    public var retry: Bool
    public var signInLost: Bool

    public init(_ message: String, retry: Bool, signInLost: Bool = false) {
        self.message = message
        self.retry = retry
        self.signInLost = signInLost
    }

    /// `status` is nil when no HTTP reply came back at all (no connection, DNS, timeout).
    public static func classify(status: Int?, body: String = "") -> BackupFailure {
        guard let status else { return BackupFailure("No connection", retry: true) }
        if status == 401 { return BackupFailure("Dropbox needs connecting again", retry: false, signInLost: true) }
        if status == 409 && body.contains("insufficient_space") { return BackupFailure("Your Dropbox is full", retry: false) }
        if status == 429 || status >= 500 { return BackupFailure("Dropbox is busy", retry: true) }
        return BackupFailure("Dropbox refused the upload (error \(status))", retry: false)
    }
}

/// Seconds to wait before retry number `attempt` (1-based): one minute, doubling, capped at an hour.
public func backupRetryDelay(attempt: Int) -> Double {
    let n = max(1, attempt)
    return min(3600, 60 * pow(2, Double(min(n - 1, 10))))
}

/// A small SHA-256 (FIPS 180-4), so the logic package needs no CryptoKit and still builds on Linux.
public enum SHA256 {
    private static let k: [UInt32] = [
        0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
        0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
        0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
        0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
    ]

    public static func hash(_ message: [UInt8]) -> [UInt8] {
        var h: [UInt32] = [0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19]
        var bytes = message
        let bitLength = UInt64(message.count) &* 8
        bytes.append(0x80)
        while bytes.count % 64 != 56 { bytes.append(0) }
        for i in (0..<8).reversed() { bytes.append(UInt8(truncatingIfNeeded: bitLength >> (UInt64(i) * 8))) }

        var w = [UInt32](repeating: 0, count: 64)
        for chunk in stride(from: 0, to: bytes.count, by: 64) {
            for i in 0..<16 {
                let j = chunk + i * 4
                w[i] = UInt32(bytes[j]) << 24 | UInt32(bytes[j + 1]) << 16 | UInt32(bytes[j + 2]) << 8 | UInt32(bytes[j + 3])
            }
            for i in 16..<64 {
                let s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >> 3)
                let s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >> 10)
                w[i] = w[i - 16] &+ s0 &+ w[i - 7] &+ s1
            }
            var a = h[0], b = h[1], c = h[2], d = h[3], e = h[4], f = h[5], g = h[6], hh = h[7]
            for i in 0..<64 {
                let s1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25)
                let ch = (e & f) ^ (~e & g)
                let t1 = hh &+ s1 &+ ch &+ k[i] &+ w[i]
                let s0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22)
                let maj = (a & b) ^ (a & c) ^ (b & c)
                let t2 = s0 &+ maj
                hh = g; g = f; f = e; e = d &+ t1
                d = c; c = b; b = a; a = t1 &+ t2
            }
            h[0] = h[0] &+ a; h[1] = h[1] &+ b; h[2] = h[2] &+ c; h[3] = h[3] &+ d
            h[4] = h[4] &+ e; h[5] = h[5] &+ f; h[6] = h[6] &+ g; h[7] = h[7] &+ hh
        }
        return h.flatMap { v in (0..<4).map { UInt8(truncatingIfNeeded: v >> (24 - UInt32($0) * 8)) } }
    }

    private static func rotr(_ x: UInt32, _ n: UInt32) -> UInt32 { (x >> n) | (x << (32 - n)) }
}
