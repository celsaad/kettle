import XCTest

/// What only an iPad does to Kettle (#797): it turns, its window shrinks, and its share sheet is a popover that has
/// to point at something. The layouts themselves are `:ui`'s to test. Skipped on an iPhone.
///
/// It starts from a window as wide as the screen, as a fresh install's is, and leaves it so.
@MainActor
final class PadTest: XCTestCase {
    private let app = XCUIApplication()
    private let board = XCUIApplication(bundleIdentifier: "com.apple.springboard")

    override func setUp() async throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .pad, "An iPad's own")
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .portrait
        app.launchArguments = ["-AppleLanguages", "(en)"]
    }

    override func tearDown() async throws { XCUIDevice.shared.orientation = .portrait }

    /// UIKit stops an app whose popover has no anchor, so each of the places that shares would crash there.
    func testEveryShareOpens() throws {
        // The log's waits for a session.
        try start()
        app.buttons["Log set"].firstMatch.tap()
        end()
        for (link, share) in [
            ("your-file", "Share the brief"), ("your-file", "Share file"), ("your-file", "Export log"),
            ("library-yaml?id=pushups", "Share"), ("import", "Send the format"),
        ] {
            try open(link)
            let row = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", share)).firstMatch
            XCTAssertTrue(row.waitForExistence(timeout: 20), "\(link) has no \(share)")
            XCTAssertTrue(row.isEnabled, "\(share) can't be tapped")
            row.tap()
            let outside = labelled("dismiss popup")
            XCTAssertTrue(outside.waitForExistence(timeout: 10), "\(share) didn't open: the app is \(app.state.rawValue)")
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.02, dy: 0.98)).tap()
            XCTAssertTrue(outside.waitForNonExistence(timeout: 5), "\(share) stayed open")
        }
    }

    /// Turned, the 11-inch crosses 840pt, where the reps step splits in two: the same set, what was entered on it, and
    /// then the same rest, still counting.
    func testTurningKeepsTheStepAndItsClock() throws {
        try start()
        XCTAssertLessThan(app.frame.width, 840)
        for _ in 0..<2 { app.buttons["Increase Reps"].firstMatch.tap() }
        let entered = labelled("Reps done: ").label
        turn(.landscapeLeft)
        XCTAssertGreaterThanOrEqual(app.frame.width, 840)
        XCTAssertTrue(labelled("set 1 of 3").exists, "Turning left the set")
        XCTAssertEqual(labelled("Reps done: ").label, entered)

        app.buttons["Log set"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Skip rest"].firstMatch.waitForExistence(timeout: 5), "The set wasn't logged")
        let before = try restLeft(), asked = Date()
        // Longer than the difference allowed below, or a clock that had stopped would pass.
        sleep(6)
        turn(.portrait)
        let passed = Date().timeIntervalSince(asked)
        XCTAssertEqual(Double(before - (try restLeft())), passed, accuracy: 2, "The rest's clock was moved")
        end()
    }

    /// As small as iPadOS lets it go, which is a phone's width and not quite "short": everything a set needs is there.
    func testASetIsLoggedInTheSmallestWindow() throws {
        try start()
        let window = PadWindow(app)
        // Whatever happens: iPadOS would start the next test in the small window.
        addTeardownBlock { @MainActor in window.fill() }
        window.shrink()
        let more = app.buttons["Increase Reps"].firstMatch
        // Not `app.swipeUp()`, which would swipe where the window was.
        for _ in 0..<4 where !more.isHittable {
            let middle = CGPoint(x: window.frame.midX, y: window.frame.midY)
            window.drag(from: CGPoint(x: middle.x, y: middle.y + 60), to: CGPoint(x: middle.x, y: middle.y - 60))
        }
        XCTAssertTrue(more.isHittable, "The rep counter can't be reached")
        more.tap()
        app.buttons["Log set"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Skip rest"].firstMatch.waitForExistence(timeout: 5), "The set wasn't logged")
        end()
    }

    private func turn(_ way: UIDeviceOrientation) {
        XCUIDevice.shared.orientation = way
        sleep(2)
    }

    private func open(_ link: String) throws { app.open(try XCTUnwrap(URL(string: "kettle://" + link))) }

    private func start() throws {
        try open("session?workoutId=foundations-push")
        // iOS asks once ever, over the first count-in, and its question takes every tap until it is answered.
        let allow = board.buttons["Allow"].firstMatch
        if allow.waitForExistence(timeout: 5) { allow.tap() }
        XCTAssertTrue(app.buttons["Log set"].firstMatch.waitForExistence(timeout: 60), "The workout didn't start")
    }

    /// The rest's "0:42", in seconds.
    private func restLeft() throws -> Int {
        let clock = app.descendants(matching: .any).matching(NSPredicate(format: "label MATCHES '[0-9]:[0-9]{2}'")).firstMatch
        let parts = clock.label.split(separator: ":").compactMap { Int($0) }
        return try XCTUnwrap(parts.count == 2 ? parts[0] * 60 + parts[1] : nil, "No clock")
    }

    private func end() {
        app.buttons["End"].firstMatch.tap()
        for name in ["Save and end", "Done"] {
            let button = app.buttons[name].firstMatch
            XCTAssertTrue(button.waitForExistence(timeout: 10), "No \(name)")
            sleep(1)
            button.tap()
        }
        XCTAssertTrue(app.buttons["Done"].firstMatch.waitForNonExistence(timeout: 5), "Done left it open")
    }

    private func labelled(_ words: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch
    }
}
