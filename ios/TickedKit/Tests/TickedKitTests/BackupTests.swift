import Foundation
import XCTest
@testable import TickedKit

/// The same cases as the Android app's BackupPlanTest, so both apps name, prune and sign in the same way.
final class BackupTests: XCTestCase {

    private func utcDate(_ y: Int, _ m: Int, _ d: Int) -> (Date, Calendar) {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: "UTC")!
        return (cal.date(from: DateComponents(year: y, month: m, day: d, hour: 12))!, cal)
    }

    func testNamesOneFilePerDevicePerDay() {
        let (dec10, cal) = utcDate(2026, 12, 10)
        XCTAssertEqual("ticked-backup-2026-12-10-iphone17-2.json", BackupPlan.fileName(date: dec10, model: "iPhone17,2", calendar: cal))
        let (jan2, _) = utcDate(2026, 1, 2)
        XCTAssertEqual("ticked-backup-2026-01-02-ipad16-5.json", BackupPlan.fileName(date: jan2, model: "iPad16,5", calendar: cal))
        XCTAssertEqual("ticked-backup-2026-12-10-pixel-10-pro-xl.json", BackupPlan.fileName(date: dec10, model: "Pixel 10 Pro XL", calendar: cal))
    }

    func testSlugKeepsOnlySafeCharacters() {
        XCTAssertEqual("a-b-c", BackupPlan.slug("  A/b__C!! "))
        XCTAssertEqual("device", BackupPlan.slug("***"))
        XCTAssertEqual("device", BackupPlan.slug(""))
        XCTAssertLessThanOrEqual(BackupPlan.slug(String(repeating: "x", count: 100)).count, 40)
        XCTAssertFalse(BackupPlan.slug(String(repeating: "ab ", count: 30)).hasSuffix("-"))
    }

    func testPrunesOnlyOurOldestFiles() {
        let ours = (1...5).map { "ticked-backup-2026-12-0\($0)-pixel.json" }
        let others = ["pixel-2026-12-10-final.json", "notes.txt", "ticked-backup-readme.md"]
        let gone = BackupPlan.toPrune(others + ours.shuffled(), device: "pixel", keep: 3)
        XCTAssertEqual(["ticked-backup-2026-12-02-pixel.json", "ticked-backup-2026-12-01-pixel.json"], gone)
    }

    func testAQuietDeviceKeepsItsBackups() {
        let phone = (1...31).map { String(format: "ticked-backup-2026-12-%02d-iphone17-2.json", $0) }
        let pad = ["ticked-backup-2026-12-01-ipad16-5.json"]
        let names = phone + pad
        XCTAssertEqual(["ticked-backup-2026-12-01-iphone17-2.json"], BackupPlan.toPrune(names, device: "iphone17-2"))
        XCTAssertEqual([], BackupPlan.toPrune(names, device: "ipad16-5"))
    }

    func testDeviceNamesThatShareAnEndingStayApart() {
        let names = ["ticked-backup-2026-12-01-x-y.json", "ticked-backup-2026-12-02-y.json"]
        XCTAssertEqual(["ticked-backup-2026-12-01-x-y.json"], BackupPlan.toPrune(names, device: "x-y", keep: 0))
        XCTAssertEqual("y", BackupPlan.deviceOf("ticked-backup-2026-12-02-y.json"))
        XCTAssertNil(BackupPlan.deviceOf("ticked-backup-readme.md"))
        XCTAssertNil(BackupPlan.deviceOf("ticked-backup-2026-1x-02-y.json"))
        XCTAssertNil(BackupPlan.deviceOf("ticked-backup-2026-12-02-Y.json"))
    }

    func testPrunesNothingUnderTheLimit() {
        XCTAssertEqual([], BackupPlan.toPrune(["ticked-backup-2026-12-01-pixel.json"], device: "pixel"))
    }

    func testRetriesOnlyWhatCanRecover() {
        XCTAssertTrue(BackupFailure.classify(status: nil).retry)
        XCTAssertTrue(BackupFailure.classify(status: 429).retry)
        XCTAssertTrue(BackupFailure.classify(status: 503).retry)
        let full = BackupFailure.classify(status: 409, body: #"{"error_summary": "path/insufficient_space/.."}"#)
        XCTAssertEqual("Your Dropbox is full", full.message)
        XCTAssertFalse(full.retry)
        XCTAssertTrue(BackupFailure.classify(status: 401).signInLost)
        XCTAssertFalse(BackupFailure.classify(status: 409, body: #"{"error_summary": "path/conflict/"}"#).retry)
    }

    func testRetryDelayDoublesUpToAnHour() {
        XCTAssertEqual(60, backupRetryDelay(attempt: 1))
        XCTAssertEqual(120, backupRetryDelay(attempt: 2))
        XCTAssertEqual(3600, backupRetryDelay(attempt: 30))
    }

    func testSha256MatchesKnownDigests() {
        func hex(_ s: String) -> String { SHA256.hash(Array(s.utf8)).map { String(format: "%02x", $0) }.joined() }
        XCTAssertEqual("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", hex(""))
        XCTAssertEqual("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hex("abc"))
        XCTAssertEqual(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            hex("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq")
        )
    }

    func testPkceMatchesTheRfcExample() {
        // RFC 7636 appendix B.
        let verifier = Pkce.verifier([
            116, 24, 223, 180, 151, 153, 224, 37, 79, 250, 96, 125, 216, 173, 187, 186, 22, 212, 37, 77, 105, 214,
            191, 240, 91, 88, 5, 88, 83, 132, 141, 121,
        ])
        XCTAssertEqual("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk", verifier)
        XCTAssertEqual("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Pkce.challenge(verifier))
    }

    func testAuthorizeUrlAsksForOfflineAccessWithS256() {
        let url = Pkce.authorizeURL(appKey: "key123", challenge: "abc")
        XCTAssertTrue(url.hasPrefix("https://www.dropbox.com/oauth2/authorize?client_id=key123&"))
        XCTAssertTrue(url.contains("token_access_type=offline"))
        XCTAssertTrue(url.contains("code_challenge=abc&code_challenge_method=S256"))
    }
}
