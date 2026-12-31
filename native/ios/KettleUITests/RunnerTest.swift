import XCTest

/// A running workout under the iPhone's own gestures and links (#776): what a finger or another app does to it is
/// only UIKit's to show. How a session runs is Kotlin's to test, and `scripts/ios-session-check.sh`'s to check.
@MainActor
final class RunnerTest: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false }

    func testASwipeLeavesTheRunnersSheetAndAFlickClosesIt() throws {
        try start()
        app.buttons["End"].firstMatch.tap()
        let grabber = labelled("Drag handle")
        XCTAssertTrue(grabber.waitForExistence(timeout: 5), "End didn't ask")
        settle(grabber)

        // Slowly, then as a flick, which is over before much could notice it was a swipe.
        for speed in [XCUIGestureVelocity.slow, 5000] {
            swipeFromEdge(speed)
            XCTAssertFalse(grabber.waitForNonExistence(timeout: 1.5), "The swipe closed the sheet")
        }
        // Short of what a drag needs, so only its speed closes it. A few tries: a made-up flick this short is a
        // handful of touches, too few to read the same speed from each time.
        for _ in 0..<4 where grabber.exists {
            let from = grabber.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
            from.press(
                forDuration: 0.01, thenDragTo: from.withOffset(CGVector(dx: 0, dy: 80)), withVelocity: 3000,
                thenHoldForDuration: 0)
            sleep(1)
        }
        XCTAssertTrue(grabber.waitForNonExistence(timeout: 5), "The flick left the sheet open")

        // With nothing open the swipe asks, as Android's back does, and never ends anything by itself.
        swipeFromEdge()
        XCTAssertTrue(labelled("End the session early?").waitForExistence(timeout: 5), "The swipe didn't ask")
        end()
    }

    func testALinkLeavesARunningWorkoutAlone() throws {
        try start()
        for link in ["kettle://session?workoutId=foundations-pull", "kettle://settings"] {
            XCUIDevice.shared.system.open(try XCTUnwrap(URL(string: link)))
            let ask = XCUIApplication(bundleIdentifier: "com.apple.springboard").buttons["Open"].firstMatch
            if ask.waitForExistence(timeout: 3) { ask.tap() }
            XCTAssertTrue(app.wait(for: .runningForeground, timeout: 10))
            XCTAssertFalse(labelled("Get ready").waitForExistence(timeout: 2), "\(link) counted in another workout")
            XCTAssertTrue(app.buttons["End"].firstMatch.exists, "\(link) took the runner's place")
        }
        app.buttons["End"].firstMatch.tap()
        end()
        XCTAssertFalse(labelled("Appearance").exists, "Settings was opened under the runner")
    }

    /// By a link to an app that isn't running, as a shortcut on the Home Screen would, and past the count-in.
    private func start() throws {
        app.launchArguments = ["-AppleLanguages", "(en)"]
        app.open(try XCTUnwrap(URL(string: "kettle://session?workoutId=foundations-push")))
        // iOS asks once ever, over the first count-in, and its question takes every tap until it is answered.
        let allow = XCUIApplication(bundleIdentifier: "com.apple.springboard").buttons["Allow"].firstMatch
        if allow.waitForExistence(timeout: 5) { allow.tap() }
        // The count-in has an End too, which leaves it unasked.
        XCTAssertTrue(app.buttons["Log set"].firstMatch.waitForExistence(timeout: 60), "The workout didn't start")
    }

    private func end() {
        let save = app.buttons["Save and end"].firstMatch
        XCTAssertTrue(save.waitForExistence(timeout: 5), "End didn't ask")
        settle(save)
        save.tap()
        let done = app.buttons["Done"].firstMatch
        XCTAssertTrue(done.waitForExistence(timeout: 10), "The workout didn't end")
        settle(done)
        done.tap()
        XCTAssertTrue(done.waitForNonExistence(timeout: 5), "Done left it open")
    }

    /// Until it has stopped moving: a tap on something still sliding in lands beside it.
    private func settle(_ element: XCUIElement) {
        var last = CGRect.null
        while element.frame != last {
            last = element.frame
            usleep(150_000)
        }
    }

    private func swipeFromEdge(_ speed: XCUIGestureVelocity = .slow) {
        let edge = app.coordinate(withNormalizedOffset: CGVector(dx: 0.002, dy: 0.4))
        edge.press(
            forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.4)),
            withVelocity: speed, thenHoldForDuration: speed == .slow ? 0.1 : 0)
    }

    private func labelled(_ words: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch
    }
}
