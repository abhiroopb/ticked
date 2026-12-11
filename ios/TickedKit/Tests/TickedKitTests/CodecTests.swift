import Foundation
import XCTest
@testable import TickedKit

final class CodecTests: XCTestCase {

    private let data = AppData(
        lists: [
            Checklist(
                id: "t", name: "Travel", icon: "luggage", color: 1, style: .normal,
                sections: [ChecklistSection(id: "s1", title: "Errands", items: [
                    Item(id: "a", text: "Buy stamps", note: "https://example.com/stamps"), Item(id: "b", text: "Socks"),
                ])]
            ),
            Checklist(id: "e", name: "Go bag", icon: "fire", color: 6, style: .emergency,
                      sections: [ChecklistSection(id: "s2", title: "", items: [Item(id: "x", text: "Leash")])]),
        ],
        runs: [Run(id: "r", listId: "t", name: "Japan", date: "2026-12-18", startedAt: 5, checked: ["a"])],
        history: [HistoryEntry(id: "h", listId: "e", listName: "Go bag", icon: "fire", name: "", date: nil,
                               startedAt: 1, finishedAt: 2, done: 1, total: 1)]
    )

    func testRoundTrip() throws {
        XCTAssertEqual(data, try Codec.decode(Codec.encode(data)))
    }

    func testLinksAreNotEscaped() {
        XCTAssertTrue(Codec.encode(data).contains("https://example.com/stamps"))
    }

    func testRefusesOtherFiles() throws {
        let bad = [
            "not json",
            #"{"notes":[]}"#,
            #"{"format":"ticked-backup","version":99,"lists":[]}"#,
            #"{"format":"ticked-backup","lists":{}}"#,
            #"{"format":"ticked-backup","lists":null}"#,
            #"{"format":"ticked-backup","lists":[1,2]}"#,
        ]
        for text in bad {
            XCTAssertThrowsError(try Codec.decode(text), text) { XCTAssertTrue($0 is Codec.NotABackup) }
        }
        XCTAssertEqual(0, try Codec.decode(#"{"format":"ticked-backup","lists":[]}"#).lists.count)
    }

    func testLenientReadFillsGaps() throws {
        var n = 0
        let d = try Codec.decode(
            #"""
            {"format":"ticked-backup","lists":[{"name":"Ski trip","sections":[{"items":[{"text":"Helmet"},{"text":"  "},{"id":"dup","text":"Boots"},{"id":"dup","text":"Gloves"}]}]}],
             "runs":[{"listId":"nope","checked":["x"]}]}
            """#
        ) { n += 1; return "gen\(n)" }
        XCTAssertEqual(1, d.lists.count)
        let l = d.lists[0]
        XCTAssertEqual("checklist", l.icon)
        XCTAssertEqual(["Helmet", "Boots", "Gloves"], l.sections[0].items.map(\.text))
        XCTAssertEqual(3, Set(l.sections[0].items.map(\.id)).count)
        XCTAssertTrue(d.runs.isEmpty) // a run for a list that is not there is dropped
    }

    func testNullsReadAsMissingAndOneEmergencyList() throws {
        let d = try Codec.decode(
            #"""
            {"format":"ticked-backup","lists":[
              {"id":null,"name":null,"style":"emergency","sections":[]},
              {"id":"b","name":"Second","style":"emergency","sections":[]}]}
            """#
        )
        XCTAssertEqual("Untitled list", d.lists[0].name)
        XCTAssertNotEqual("null", d.lists[0].id)
        XCTAssertEqual([.emergency, .normal], d.lists.map(\.style))
    }

    func testNullDateStaysNull() throws {
        var d = data
        d.runs = [Run(id: "r", listId: "t", name: "", date: nil, startedAt: 0, checked: [])]
        XCTAssertNil(try Codec.decode(Codec.encode(d)).runs[0].date)
    }

    /// A backup written by the Android app (org.json, unordered keys, a big millisecond clock) reads the same here.
    func testReadsAnAndroidBackup() throws {
        let android = #"""
        {
          "version": 1,
          "format": "ticked-backup",
          "lists": [{"sections": [{"items": [{"text": "Towels", "id": "i1"}], "title": "", "id": "s1"}],
                     "style": "normal", "color": 3, "icon": "beach", "name": "Beach day", "id": "l1"}],
          "runs": [{"checked": ["i1"], "startedAt": 1765400000000, "name": "", "listId": "l1", "id": "r1"}],
          "history": []
        }
        """#
        let d = try Codec.decode(android)
        XCTAssertEqual(1_765_400_000_000, d.runs[0].startedAt)
        XCTAssertTrue(progressOf(d.lists[0], d.runs[0]).complete)
    }

    func testStoreSavesAndLoads() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("ticked-\(randomId())")
        let f = dir.appendingPathComponent("ticked.json")
        let s = Store(file: f)
        XCTAssertEqual(Loaded(data: AppData()), s.load())
        try s.save(data)
        XCTAssertEqual(Loaded(data: data), Store(file: f).load())
        try s.keepBeforeRestore()
        XCTAssertEqual(try String(contentsOf: f, encoding: .utf8),
                       try String(contentsOf: dir.appendingPathComponent("ticked.json.before-restore"), encoding: .utf8))
    }

    func testStoreSetsAsideAnUnreadableFile() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("ticked-\(randomId())")
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let f = dir.appendingPathComponent("ticked.json")
        try Data("{broken".utf8).write(to: f)
        let got = Store(file: f).load()
        XCTAssertEqual(AppData(), got.data)
        XCTAssertTrue(got.setAside!.lastPathComponent.hasPrefix("ticked.json.unreadable-"))
        XCTAssertEqual("{broken", try String(contentsOf: f, encoding: .utf8)) // a load never overwrites the original
    }
}
