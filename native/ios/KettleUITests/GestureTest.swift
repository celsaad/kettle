import XCTest

/// The iPhone's own gestures, driven by a finger (#770): a page that goes with a swipe in from the edge,
/// sheets that ignore it, and a flick on the grabber. What each moves is `:ui`'s to test; these are what
/// only UIKit's touches show, since a flick there once read as no speed at all (CMP-10830).
@MainActor
final class GestureTest: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws {
        app.launchArguments = ["-AppleLanguages", "(en)"]
        app.launch()
    }

    func testAFlickOnTheGrabberClosesASheet() {
        openSheet()
        // Short of the quarter of the sheet a drag needs, and at a speed the grabber's own reading missed.
        let grabber = labelled("Drag handle").coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        grabber.press(
            forDuration: 0.01, thenDragTo: grabber.withOffset(CGVector(dx: 0, dy: 150)), withVelocity: 2000,
            thenHoldForDuration: 0)
        XCTAssertTrue(labelled("Drag handle").waitForNonExistence(timeout: 5), "The flick left the sheet open")
    }

    /// A page goes back with a swipe from the edge; a sheet, and then a tab's own screen, stay.
    func testTheEdgeSwipeLeavesAPageAndNothingElse() {
        openSheet()
        swipeFromEdge()
        XCTAssertTrue(labelled("Drag handle").exists, "The swipe closed the sheet")
        labelled("Close").tap()
        XCTAssertTrue(labelled("Drag handle").waitForNonExistence(timeout: 5), "The close button left the sheet open")

        XCTAssertTrue(labelled("Back").exists, "Settings isn't under its sheet")
        swipeFromEdge()
        XCTAssertTrue(labelled("Back").waitForNonExistence(timeout: 5), "The swipe didn't go back")
        swipeFromEdge()
        XCTAssertTrue(app.buttons["Settings"].exists, "The swipe left Today")
    }

    /// Settings' import and export sheet, over Settings.
    private func openSheet() {
        XCTAssertTrue(app.buttons["Settings"].waitForExistence(timeout: 60), "Today never opened")
        app.buttons["Settings"].tap()
        XCTAssertTrue(labelled("Back").waitForExistence(timeout: 5), "Settings didn't open")
        app.swipeUp()
        let row = labelled("Import & export")
        // Still before it's tapped: a tap on a moving list only stops it.
        var last = CGRect.null
        while row.frame != last {
            last = row.frame
            Thread.sleep(forTimeInterval: 0.2)
        }
        row.tap()
        XCTAssertTrue(labelled("Drag handle").waitForExistence(timeout: 5), "The sheet didn't open")
    }

    private func swipeFromEdge() {
        let edge = app.coordinate(withNormalizedOffset: CGVector(dx: 0.002, dy: 0.5))
        edge.press(
            forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.5)),
            withVelocity: .slow, thenHoldForDuration: 0.1)
    }

    private func labelled(_ words: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch
    }
}
