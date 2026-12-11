import XCTest

/// Saves README screenshots from the sample data. It runs only when CI sets TEST_RUNNER_SHOTS_DIR and
/// TEST_RUNNER_SHOTS_PREFIX (xcodebuild passes them on without the prefix), so a normal test run skips it.
final class ScreenshotTests: XCTestCase {

    func testScreenshots() throws {
        let env = ProcessInfo.processInfo.environment
        guard let dir = env["SHOTS_DIR"], let prefix = env["SHOTS_PREFIX"], !dir.isEmpty else {
            throw XCTSkip("Screenshots are taken only when SHOTS_DIR and SHOTS_PREFIX are set.")
        }
        let screens = prefix == "ipad" ? ["home", "run"] : ["home", "run", "emergency", "edit", "dropbox"]
        for screen in screens {
            let app = XCUIApplication()
            switch screen {
            case "home": app.launchArguments = ["-sampleData"]
            case "dropbox": app.launchArguments = ["-sampleData", "-dropboxPreview"]
            default: app.launchArguments = ["-sampleData", "-screen", screen]
            }
            app.launch()
            switch screen {
            case "dropbox":
                let more = app.buttons["More"]
                _ = more.waitForExistence(timeout: 20)
                more.tap()
                let item = app.buttons["Dropbox backup"]
                _ = item.waitForExistence(timeout: 5)
                item.tap()
                _ = app.buttons["Open Dropbox"].waitForExistence(timeout: 10)
            case "run", "emergency":
                _ = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Finish")).firstMatch
                    .waitForExistence(timeout: 20)
            case "edit":
                _ = app.buttons["Details"].waitForExistence(timeout: 20)
            default:
                _ = app.buttons["More for Weekend away"].waitForExistence(timeout: 20)
            }
            // Let springs and progress bars settle.
            Thread.sleep(forTimeInterval: 1.5)
            let png = XCUIScreen.main.screenshot().pngRepresentation
            try png.write(to: URL(fileURLWithPath: dir).appendingPathComponent("\(prefix)-\(screen).png"))
            app.terminate()
        }
    }
}
