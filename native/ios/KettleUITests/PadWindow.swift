import XCTest

/// Kettle's window on an iPad, sized by its corner as a finger does. iPadOS keeps the size from one launch to the
/// next, so whoever shrinks it fills the screen again after.
@MainActor
struct PadWindow {
    private let app: XCUIApplication
    private let screen = XCUIApplication(bundleIdentifier: "com.apple.springboard")

    init(_ app: XCUIApplication) { self.app = app }

    var frame: CGRect { app.windows.firstMatch.frame }

    /// As small as iPadOS lets it go.
    func shrink() {
        drag(from: corner, to: CGPoint(x: frame.minX + 60, y: frame.minY + 60))
        XCTAssertLessThan(frame.width, 600, "The window didn't shrink")
        print("SMALLEST \(frame.size)")
    }

    /// By its bar into the screen's corner, then out to the opposite one.
    func fill() {
        drag(from: CGPoint(x: frame.midX, y: frame.minY + 12), to: CGPoint(x: frame.width / 2, y: 40))
        let whole = screen.frame
        drag(from: corner, to: CGPoint(x: whole.maxX - 2, y: whole.maxY - 2))
        XCTAssertEqual(frame.width, whole.width, accuracy: 40, "The window didn't grow back")
    }

    /// On the screen, not in the app: the app's own coordinates start wherever its window does.
    func drag(from: CGPoint, to: CGPoint) {
        func at(_ point: CGPoint) -> XCUICoordinate {
            screen.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: point.x, dy: point.y))
        }
        at(from).press(forDuration: 0.3, thenDragTo: at(to), withVelocity: .slow, thenHoldForDuration: 0.3)
        sleep(2)
    }

    private var corner: CGPoint { CGPoint(x: frame.maxX - 8, y: frame.maxY - 8) }
}
