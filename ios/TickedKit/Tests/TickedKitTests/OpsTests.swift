import XCTest
@testable import TickedKit

final class OpsTests: XCTestCase {

    private func sample() -> AppData {
        let travel = Checklist(
            id: "t", name: "Travel", icon: "luggage", color: 0, style: .normal,
            sections: [
                ChecklistSection(id: "s1", title: "Errands", items: [Item(id: "a", text: "Fill the tank"), Item(id: "b", text: "Buy a map")]),
                ChecklistSection(id: "s2", title: "Clothes", items: [Item(id: "c", text: "Socks")]),
            ]
        )
        let evac = Checklist(id: "e", name: "Go bag", icon: "fire", color: 6, style: .emergency,
                             sections: [ChecklistSection(id: "s3", title: "", items: [Item(id: "x", text: "Leash")])])
        return AppData(lists: [travel, evac])
    }

    func testStartRunIsIdempotentPerList() {
        let d1 = Ops.startRun(sample(), listId: "t", name: " Japan ", date: "2026-12-18", now: 1000, id: "r1")
        XCTAssertEqual("Japan", d1.runFor("t")?.name)
        XCTAssertEqual(d1, Ops.startRun(d1, listId: "t", name: "Other", date: nil, now: 2000, id: "r2"))
        XCTAssertEqual(d1, Ops.startRun(d1, listId: "missing", name: "", date: nil, now: 0, id: "r3"))
    }

    func testToggleAndProgress() {
        var d = Ops.startRun(sample(), listId: "t", name: "", date: nil, now: 0, id: "r")
        d = Ops.toggle(d, listId: "t", itemId: "a")
        d = Ops.toggle(d, listId: "t", itemId: "c")
        XCTAssertEqual(2, progressOf(d.list("t")!, d.runFor("t")).done)
        d = Ops.toggle(d, listId: "t", itemId: "a")
        let p = progressOf(d.list("t")!, d.runFor("t"))
        XCTAssertEqual(1, p.done)
        XCTAssertEqual(3, p.total)
        XCTAssertFalse(p.complete)
    }

    func testFinishFilesHistoryAndResets() {
        var d = Ops.startRun(sample(), listId: "t", name: "Japan", date: "2026-12-18", now: 1_000, id: "r")
        for id in ["a", "b", "c"] { d = Ops.toggle(d, listId: "t", itemId: id) }
        XCTAssertTrue(progressOf(d.list("t")!, d.runFor("t")).complete)
        d = Ops.finishRun(d, listId: "t", now: 61_000, id: "h1")
        XCTAssertNil(d.runFor("t"))
        XCTAssertEqual(1, d.history.count)
        let h = d.history[0]
        XCTAssertEqual("Japan", h.name)
        XCTAssertEqual(3, h.done)
        XCTAssertEqual(3, h.total)
        XCTAssertEqual("Travel", h.listName)
        XCTAssertEqual(0, progressOf(d.list("t")!, d.runFor("t")).done)
        d = Ops.startRun(d, listId: "t", name: "", date: nil, now: 70_000, id: "r2")
        XCTAssertTrue(d.runFor("t")!.checked.isEmpty) // a new run starts clean
    }

    func testHistoryIsCapped() {
        var d = sample()
        for i in 0..<(historyLimit + 5) {
            d = Ops.startRun(d, listId: "e", name: "", date: nil, now: Int64(i), id: "r\(i)")
            d = Ops.finishRun(d, listId: "e", now: Int64(i) + 1, id: "h\(i)")
        }
        XCTAssertEqual(historyLimit, d.history.count)
        XCTAssertEqual("h\(historyLimit + 4)", d.history.first?.id)
    }

    func testEditsShowUpInARunningRunAndDeletesDropTicks() {
        var d = Ops.startRun(sample(), listId: "t", name: "", date: nil, now: 0, id: "r")
        d = Ops.toggle(d, listId: "t", itemId: "c")
        d = Ops.addItem(d, listId: "t", sectionId: "s2", text: "  Hat ", id: "hat")
        XCTAssertEqual(4, progressOf(d.list("t")!, d.runFor("t")).total)
        XCTAssertEqual("Hat", d.list("t")!.sections[1].items.last?.text)
        d = Ops.deleteItem(d, listId: "t", itemId: "c")
        XCTAssertFalse(d.runFor("t")!.checked.contains("c"))
        d = Ops.toggle(d, listId: "t", itemId: "a")
        d = Ops.deleteSection(d, listId: "t", sectionId: "s1")
        XCTAssertTrue(d.runFor("t")!.checked.isEmpty)
        XCTAssertEqual(1, d.list("t")!.sections.count)
    }

    func testBlankItemsAreIgnored() {
        let d = sample()
        XCTAssertEqual(d, Ops.addItem(d, listId: "t", sectionId: "s1", text: "   ", id: "z"))
        XCTAssertEqual(d, Ops.editItem(d, listId: "t", itemId: "a", text: " ", note: ""))
    }

    func testApplyOrderMovesItemsAcrossGroups() {
        // Move Socks (c) to the top of Errands, and Fill the tank (a) into Clothes.
        let l = Ops.applyOrder(sample(), listId: "t", order: ["s:s1", "i:c", "i:b", "s:s2", "i:a"]).list("t")!
        XCTAssertEqual(["c", "b"], l.sections[0].items.map(\.id))
        XCTAssertEqual(["a"], l.sections[1].items.map(\.id))
    }

    func testApplyOrderRefusesBadOrders() {
        let d = sample()
        XCTAssertEqual(d, Ops.applyOrder(d, listId: "t", order: ["i:a", "s:s1", "i:b", "s:s2", "i:c"])) // item above the first group
        XCTAssertEqual(d, Ops.applyOrder(d, listId: "t", order: ["s:s1", "i:a", "s:s2", "i:c"])) // dropped b
        XCTAssertEqual(d, Ops.applyOrder(d, listId: "t", order: ["s:s1", "i:a", "i:b", "s:s2", "i:c", "i:zz"])) // unknown key
        XCTAssertEqual(d, Ops.applyOrder(d, listId: "t", order: Ops.flatOrder(d.list("t")!)))
    }

    func testOnlyOneEmergencyList() {
        var d = Ops.updateListMeta(sample(), listId: "t", name: "Travel", icon: "luggage", color: 0, style: .emergency)
        XCTAssertEqual("t", d.emergencyList()?.id)
        XCTAssertEqual(.normal, d.list("e")?.style)
        d = Ops.addList(d, Checklist(id: "n", name: "New", icon: "fire", color: 6, style: .emergency, sections: []))
        XCTAssertEqual(["n"], d.lists.filter { $0.style == .emergency }.map(\.id))
    }

    func testDeleteListDropsItsRunAndMoveListReorders() {
        var d = Ops.startRun(sample(), listId: "t", name: "", date: nil, now: 0, id: "r")
        d = Ops.moveList(d, listId: "e", delta: -1)
        XCTAssertEqual(["e", "t"], d.lists.map(\.id))
        XCTAssertEqual(d, Ops.moveList(d, listId: "e", delta: -1))
        d = Ops.deleteList(d, listId: "t")
        XCTAssertTrue(d.runs.isEmpty)
        XCTAssertEqual(["e"], d.lists.map(\.id))
    }

    func testMoveSectionAndRename() {
        var d = Ops.moveSection(sample(), listId: "t", sectionId: "s2", delta: -1)
        XCTAssertEqual(["s2", "s1"], d.list("t")!.sections.map(\.id))
        d = Ops.renameSection(d, listId: "t", sectionId: "s2", title: " Wear ")
        XCTAssertEqual("Wear", d.list("t")!.sections[0].title)
    }

    func testUncheckAllAndDiscard() {
        var d = Ops.startRun(sample(), listId: "t", name: "", date: nil, now: 0, id: "r")
        d = Ops.toggle(d, listId: "t", itemId: "a")
        d = Ops.uncheckAll(d, listId: "t")
        XCTAssertTrue(d.runFor("t")!.checked.isEmpty)
        d = Ops.discardRun(d, listId: "t")
        XCTAssertNil(d.runFor("t"))
        XCTAssertTrue(d.history.isEmpty)
    }

    func testSamplesHaveOneEmergencyListAndUniqueIds() {
        let lists = Samples.lists()
        XCTAssertEqual(1, lists.filter { $0.style == .emergency }.count)
        let ids = lists.map(\.id) + lists.flatMap { l in l.sections.map(\.id) + l.sections.flatMap { $0.items.map(\.id) } }
        XCTAssertEqual(ids.count, Set(ids).count)
        XCTAssertTrue(lists.allSatisfy { $0.itemCount > 0 && (0..<listColorCount).contains($0.color) })
    }

    func testSamplesOnlyFillAnEmptyApp() {
        let filled = Ops.addSamples(AppData(), Samples.lists())
        XCTAssertEqual(3, filled.lists.count)
        XCTAssertEqual(filled, Ops.addSamples(filled, Samples.lists()))
    }

    func testScreenshotDataHasARunAndHistory() {
        let d = Samples.screenshotData(now: 1_765_400_000_000)
        XCTAssertEqual(1, d.runs.count)
        XCTAssertEqual(2, d.history.count)
        XCTAssertEqual(5, progressOf(d.lists[1], d.runs[0]).done)
    }
}
