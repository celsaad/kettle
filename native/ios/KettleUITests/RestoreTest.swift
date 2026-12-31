import XCTest

/// Coming back after iOS ended Kettle in the background (#772): the same screens, and a link opens over them.
@MainActor
final class RestoreTest: XCTestCase {
    func testItReopensOnTheScreensThatWereOpen() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(en)"]
        app.open(try XCTUnwrap(URL(string: "kettle://exercise?id=pushups")))
        XCTAssertTrue(shows(app, "YAML", within: 60), "Exercise detail didn't open")
        endInBackground(app)

        app.activate()
        XCTAssertTrue(shows(app, "YAML", within: 30), "It didn't reopen on Exercise detail")
        endInBackground(app)

        app.open(try XCTUnwrap(URL(string: "kettle://settings")))
        XCTAssertTrue(shows(app, "Appearance", within: 30), "The link didn't open Settings")
        app.buttons["Back"].firstMatch.tap()
        XCTAssertTrue(shows(app, "YAML", within: 10), "Settings didn't open over Exercise detail")
    }

    /// Killed as iOS kills it, with no word to the app.
    private func endInBackground(_ app: XCUIApplication) {
        XCUIDevice.shared.press(.home)
        XCTAssertTrue(app.wait(for: .runningBackground, timeout: 10) || app.state == .runningBackgroundSuspended)
        // The screens are written as it leaves, which a slow machine can still be doing.
        sleep(1)
        app.terminate()
    }

    private func shows(_ app: XCUIApplication, _ words: String, within seconds: TimeInterval) -> Bool {
        app.descendants(matching: .any)[words].firstMatch.waitForExistence(timeout: seconds)
    }
}
