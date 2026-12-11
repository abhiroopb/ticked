import Foundation
import XCTest
@testable import TickedKit

final class FormatTests: XCTestCase {

    private var utc: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "UTC")!
        return c
    }

    func testDuration() {
        XCTAssertNil(Format.duration(ms: 59_000))
        XCTAssertEqual("4 min", Format.duration(ms: 4 * 60_000))
        XCTAssertEqual("1 h", Format.duration(ms: 60 * 60_000))
        XCTAssertEqual("1 h 12 min", Format.duration(ms: 72 * 60_000))
        XCTAssertEqual("1 day", Format.duration(ms: 25 * 3_600_000))
        XCTAssertEqual("3 days", Format.duration(ms: 3 * 86_400_000))
    }

    func testIsoDays() {
        let date = Format.day("2026-12-18", calendar: utc)
        XCTAssertNotNil(date)
        XCTAssertEqual("2026-12-18", Format.iso(date!, calendar: utc))
        XCTAssertNil(Format.day("2026-02-31", calendar: utc))
        XCTAssertNil(Format.day("soon", calendar: utc))
        XCTAssertEqual("soon", Format.shortDate("soon", calendar: utc))
    }
}
