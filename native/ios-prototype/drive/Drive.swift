// PROTOTYPE for #763. Throwaway: drags the prototype with real touches and prints what the stack did.
import XCTest

class Base: XCTestCase {
    var apple: Bool { false }
    var app = XCUIApplication(bundleIdentifier: "com.casco.kettle.proto")
    var tag: String { apple ? "B" : "A" }

    override func setUp() {
        continueAfterFailure = true
        app.launch()
        if apple { app.buttons["proto-sheet"].tap() }
    }

    var stack: String { app.staticTexts["proto-stack"].label.replacingOccurrences(of: "\n", with: "   [") + "]" }
    func say(_ what: String) { print("DRIVE \(tag) | \(what) | \(stack)") }
    func shot(_ name: String) {
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "/tmp/wf/shots/\(tag)-\(name).png"))
    }
    func link(_ path: String) { app.open(URL(string: "kettle://" + path)!); sleep(1) }
    func at(_ x: Double, _ y: Double) -> XCUICoordinate { app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)) }
    func drag(_ a: XCUICoordinate, _ b: XCUICoordinate, _ v: XCUIGestureVelocity = .slow, hold: Double = 0.4) {
        a.press(forDuration: 0.05, thenDragTo: b, withVelocity: v, thenHoldForDuration: hold); sleep(1)
    }
    /// The grabber's middle, just under the sheet's top.
    var grab: XCUICoordinate { at(0.5, apple ? 0.083 : 0.115) }

    func run_sheet() {
        link("support"); say("opened a sheet"); shot("sheet")
        drag(grab, at(0.5, 0.25)); say("grabber dragged a little, let go")
        drag(grab, at(0.5, 0.75)); say("grabber dragged most of the way")
        if stack.hasPrefix("Today") && !stack.contains("›") { link("support") }
        drag(grab, at(0.5, 0.3), XCUIGestureVelocity(3000), hold: 0); say("grabber flicked")
        if stack.hasPrefix("Today") && !stack.contains("›") { link("library-yaml") }
        drag(at(0.5, 0.35), at(0.5, 0.9), .fast, hold: 0); say("pulled down from the content")
    }

    func run_unsaved() {
        link("exercise-editor?id=plank")
        let field = app.textViews.matching(NSPredicate(format: "value BEGINSWITH 'Plank'")).firstMatch
        field.tap(); sleep(1); field.typeText("X"); shot("keyboard"); say("typed in the editor")
        drag(grab, at(0.5, 0.8)); say("dragged an unsaved editor"); shot("ask")
        let keep = app.buttons["Keep Editing"].exists ? app.buttons["Keep Editing"] : app.buttons["Keep editing"]
        if keep.exists { keep.tap() } else { at(0.08, 0.32).tap() }
        sleep(1); say("kept editing: field=\(field.exists ? "\(field.value ?? "")" : "gone")"); shot("kept")
        link("library-yaml"); say("a sheet over it"); shot("sheet-over-sheet")
        app.buttons["Close"].firstMatch.tap(); sleep(1)
        say("closed the top one: field=\(field.exists ? "\(field.value ?? "")" : "gone")")
        link("exercise?id=pushups"); say("a page over the sheet"); shot("page-over-sheet")
        drag(at(0.002, 0.5), at(0.8, 0.5)); say("edge swipe off that page"); shot("after-page")
    }

    func run_swipe() {
        link("settings"); shot("page"); say("opened a page")
        drag(at(0.002, 0.5), at(0.15, 0.5), XCUIGestureVelocity(60)); say("edge swipe, cancelled early")
        link("support"); say("a sheet over the page"); shot("sheet-over-page")
        drag(at(0.002, 0.5), at(0.8, 0.5)); say("edge swipe on the sheet")
        if stack.contains("support") { app.buttons["Close"].firstMatch.tap(); sleep(1) }
        drag(at(0.002, 0.5), at(0.8, 0.5)); say("edge swipe on the page, all the way")
        app.buttons["Library"].firstMatch.tap(); sleep(1)
        drag(at(0.002, 0.5), at(0.8, 0.5)); say("edge swipe at a tab's root"); shot("root")
    }

    func run_rest() {
        app.buttons["proto-swipe"].tap()
        link("settings"); drag(at(0.002, 0.5), at(0.8, 0.5)); say("Android swipe on a page")
        link("support"); drag(at(0.002, 0.5), at(0.8, 0.5)); say("Android swipe on a sheet")
        if stack.contains("support") { app.buttons["Close"].firstMatch.tap(); sleep(1) }
        link("exercise-editor?id=plank")
        let field = app.textViews.matching(NSPredicate(format: "value BEGINSWITH 'Plank'")).firstMatch
        field.tap(); sleep(1); field.typeText("X")
        app.buttons["Close"].firstMatch.tap(); sleep(1); say("x on an unsaved editor"); shot("x-ask")
        let discard = app.buttons["Discard Changes"].exists ? app.buttons["Discard Changes"] : app.buttons["Discard"]
        discard.tap(); sleep(1); say("discarded")
        link("support"); app.buttons["proto-sheet"].tap(); sleep(2); say("switched sheets while one was open"); shot("switched")
        app.buttons["Close"].firstMatch.tap(); sleep(1); say("closed it"); shot("switched-closed")
    }

    func run_runner() {
        link("workout-preview?workoutId=db-full-body-a"); shot("preview"); say("opened a workout")
link("session?workoutId=db-full-body-a")
        sleep(1); shot("runner-1s"); say("started it from the sheet")
        sleep(5); shot("runner"); say("running")
        drag(at(0.002, 0.5), at(0.8, 0.5)); say("edge swipe in the runner"); shot("runner-swipe")
        app.terminate(); app.launch(); if apple { app.buttons["proto-sheet"].tap() }
        app.buttons["Start session"].firstMatch.tap(); sleep(6); shot("runner-today"); say("started from Today")
    }
}

final class Flick: Base {
    func flicks() {
        for v in [1000.0, 2000, 4000, 8000] {
            for from in [0.115, 0.125] {
                link("support"); drag(at(0.5, from), at(0.5, 0.3), XCUIGestureVelocity(v), hold: 0)
                say("flick at \(Int(v)) pt/s, fix flag \(app.launchArguments)")
                if stack.contains("support") { app.buttons["Close"].firstMatch.tap(); sleep(1) }
            }
        }
    }
    func testOff() { flicks() }
    func testOn() { app.terminate(); app.launchArguments = ["dragfix"]; app.launch(); flicks() }
}

final class Theme: Base {
    func testDark() {
        link("settings"); app.descendants(matching: .any)["Dark"].firstMatch.tap(); sleep(1); shot("pin-settings")
        link("support"); shot("pin-sheet")
        app.buttons["proto-sheet"].tap(); sleep(2); shot("pin-apple")
    }
}

final class A: Base {
    func testSheet() { run_sheet() }
    func testUnsaved() { run_unsaved() }
    func testSwipe() { run_swipe() }
    func testRunner() { run_runner() }
    func testRest() { run_rest() }
}

final class B: Base {
    override var apple: Bool { true }
    func testSheet() { run_sheet() }
    func testUnsaved() { run_unsaved() }
    func testSwipe() { run_swipe() }
    func testRunner() { run_runner() }
    func testRest() { run_rest() }
}
