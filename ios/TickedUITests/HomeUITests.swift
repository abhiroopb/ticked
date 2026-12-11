import XCTest

/// Drives the app on sample data only: `-sampleData` never reads or writes the saved file.
final class HomeUITests: XCTestCase {

    override func setUp() {
        continueAfterFailure = false
    }

    private func launch(_ extra: [String] = []) -> XCUIApplication {
        let app = XCUIApplication()
        app.launchArguments = ["-sampleData"] + extra
        app.launch()
        return app
    }

    func testSampleListsShowOnHome() {
        let app = launch()
        XCTAssertTrue(app.buttons["More for Weekend away"].waitForExistence(timeout: 20))
        XCTAssertTrue(app.buttons["More for Beach day"].exists)
        XCTAssertTrue(app.staticTexts["Done lately"].exists)
    }

    func testTickAnItemInARun() {
        let app = launch()
        let card = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Weekend away")).firstMatch
        XCTAssertTrue(card.waitForExistence(timeout: 20))
        card.tap()

        let finish = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Finish with")).firstMatch
        XCTAssertTrue(finish.waitForExistence(timeout: 10))
        let before = finish.label

        let item = app.buttons["Pyjamas"]
        XCTAssertTrue(item.waitForExistence(timeout: 5))
        XCTAssertEqual("Not ticked", item.value as? String)
        item.tap()
        XCTAssertTrue(app.buttons["Pyjamas"].waitForExistence(timeout: 5))
        XCTAssertEqual("Ticked", app.buttons["Pyjamas"].value as? String)
        XCTAssertNotEqual(before, finish.label)
    }
}
