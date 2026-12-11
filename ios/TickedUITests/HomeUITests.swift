import XCTest

final class HomeUITests: XCTestCase {

    override func setUp() {
        continueAfterFailure = false
    }

    func testSampleListsShowOnHome() {
        let app = XCUIApplication()
        app.launchArguments = ["-sampleData"]
        app.launch()
        XCTAssertTrue(app.staticTexts["Weekend away"].waitForExistence(timeout: 15))
        XCTAssertTrue(app.staticTexts["Done lately"].exists)
    }
}
