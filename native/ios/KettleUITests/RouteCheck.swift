import XCTest

/// `scripts/ios-route-check.sh`'s half in the simulator (#772): every route opened by its link, then left by the
/// control its screen draws. Stops at the first step that shows another screen. Skipped without `ROUTE_CHECK`, for its
/// length: CI runs it on an iPad alone, on its side, where the panes are (#797).
///
/// The words are English ones and the seed library's, so the app is started in English, and the install has to still
/// hold the seed. The matrix describes today's routes: when one is added or changes how it presents, update it here
/// and in `scripts/route-check.sh`, whose twin it is, rather than deleting a step that starts failing.
@MainActor
final class RouteCheck: XCTestCase {
    private enum Step {
        /// Opens a path by its link; the words are then on screen.
        case open(String, String)
        /// Opens a path whose tab or section is then the selected one.
        case tab(String, String)
        /// Taps the control with this name; the words are then on screen.
        case tap(String, String)
        /// Leaves by × or Back; the first words are gone, and the second are there.
        case leave(String, gone: String, shows: String)
    }

    private static let close = "Close", back = "Back"

    /// A sheet or a page, opened over Progress and left for it.
    private static func over(_ path: String, _ words: String, by control: String = close) -> [Step] {
        [.open(path, words), .leave(control, gone: words, shows: "Progress")]
    }

    private static let steps: [Step] = [
        // Tabs, out of order, and the four-tab shell's paths, each on the tab and section that now holds its screen.
        .tab("/library", "Library"), .tab("/", "Today"), .tab("/history", "Sessions"), .tab("/programs", "Programs"),
        .tab("/analytics", "Overview"), .tab("/library?section=exercises", "Exercises"), .tab("/progress", "Progress"),
    ]
        + over("/settings", "Appearance", by: back)
        // No tips on iPhone yet, so Support closes itself. That looks like a link that did nothing: this only says
        // it leaves nothing open.
        + [.tab("/support", "Progress")]
        + over("/import", "Import library") + over("/exercise-editor", "New exercise")
        + over("/exercise-editor?id=pushups", "Edit exercise") + over("/workout-editor", "New workout")
        + over("/workout-editor?id=foundations-push", "Edit workout")
        + over("/workout-preview?workoutId=foundations-push", "Next up")
        // The one link here with an escape in it.
        + over("/workout-preview?programId=foundations&week=1&day=Day%201", "Foundations · 4 Weeks · No Equipment · Week 1 · Day 1")
        + over("/program-detail?programId=foundations", "Weeks", by: back)
        + over("/program-editor", "New program") + over("/program-editor?id=foundations", "Edit program")
        + over("/program-guide", "Writing a program by hand") + over("/session-editor", "Edit session")
        + over("/your-file", "Have an assistant write your training")
        + over("/library-yaml?id=pushups", "As YAML") + over("/exercise?id=pushups", "YAML", by: back)
        + [
            // Over one another: a link stacks, and each is left for the one it opened over.
            .open("/exercise?id=pushups", "YAML"), .tap("Edit", "Edit exercise"), .open("/program-guide", "Writing a program by hand"),
            .leave(close, gone: "Writing a program by hand", shows: "Edit exercise"), .leave(close, gone: "Edit exercise", shows: "YAML"),
            // A tab's link closes what is over the tabs.
            .tab("/library", "Library"),
            // The runner, past its count-in: End doesn't ask during one, and a slow Mac outlasts it before the tap.
            .open("/session?workoutId=foundations-push", "Log set"), .tap("End", "End the session early?"),
            .tap("Save and end", "Edit log"), .leave("Done", gone: "Edit log", shows: "Library"),
            .tab("/", "Today"),
        ]

    private let app = XCUIApplication()
    private let allow = XCUIApplication(bundleIdentifier: "com.apple.springboard").buttons["Allow"].firstMatch

    func testEveryRoute() throws {
        try XCTSkipUnless(ProcessInfo.processInfo.environment["ROUTE_CHECK"] == "1", "scripts/ios-route-check.sh runs it")
        continueAfterFailure = false
        let landscape = ProcessInfo.processInfo.environment["LANDSCAPE"] == "1"
        XCUIDevice.shared.orientation = landscape ? .landscapeLeft : .portrait
        // Teardown blocks, which a failed step runs and a `defer` doesn't, last one first.
        addTeardownBlock { @MainActor in XCUIDevice.shared.orientation = .portrait }
        app.launchArguments = ["-AppleLanguages", "(en)"]
        app.launch()
        let smallest = ProcessInfo.processInfo.environment["SMALLEST"] == "1" ? PadWindow(app) : nil
        if let smallest {
            // However it ends: iPadOS would start the next run in the small window.
            addTeardownBlock { @MainActor in smallest.fill() }
            smallest.shrink()
        }
        for (index, step) in Self.steps.enumerated() {
            try take(step)
            guard waitUntil(step) else {
                XCTFail("Step \(index + 1), \(step), didn't land. On screen: \(words())")
                return
            }
            print("STEP \(index + 1)  \(step)")
        }
        if smallest == nil {
            let window = app.frame.size
            XCTAssertEqual(window.width > window.height, landscape, "The window isn't the way up it was asked for")
            // By the longer side, since the home screen keeps its own way up behind a turned app, and on an iPad
            // alone: an open iPhone Duo's answers with the size of its outer display.
            if UIDevice.current.userInterfaceIdiom == .pad {
                let screen = XCUIApplication(bundleIdentifier: "com.apple.springboard").frame.size
                let longer = max(screen.width, screen.height)
                XCTAssertEqual(max(window.width, window.height), longer, accuracy: 40, "The window isn't the screen's")
            }
        }
        print("STEPS \(Self.steps.count)")
    }

    private func take(_ step: Step) throws {
        switch step {
        case let .open(path, _), let .tab(path, _): try follow(path)
        case let .tap(name, _): tap(name)
        case let .leave(control, _, _): tap(control)
        }
    }

    /// Once it has stopped moving: a tap on a sheet still sliding in lands where its × was.
    private func tap(_ name: String) {
        let control = app.buttons[name].firstMatch
        var last = CGRect.null
        for _ in 0..<20 {
            let now = control.frame
            if now == last { break }
            last = now
            usleep(100_000)
        }
        control.tap()
    }

    private func landed(_ step: Step, on screen: XCUIElementSnapshot) -> Bool {
        switch step {
        case let .open(_, words), let .tap(_, words): screen.has(words)
        // A tab's link closes whatever is over the tabs.
        case let .tab(_, name): shows(name, on: screen) && !screen.has(Self.close)
        case let .leave(_, gone, words): !screen.has(gone) && screen.has(words)
        }
    }

    /// Its tab or section selected. From 600pt wide Progress draws its two sections side by side, with none to select.
    private func shows(_ name: String, on screen: XCUIElementSnapshot) -> Bool {
        if screen.frame.width >= 600, ["Overview", "Sessions"].contains(name) {
            return screen.has(name) && screen.has("Progress", selected: true)
        }
        return screen.has(name, selected: true)
    }

    /// Every name on screen, for a step that didn't land.
    private func words() -> String {
        func names(_ element: XCUIElementSnapshot) -> [String] { [element.label] + element.children.flatMap(names) }
        return (try? app.snapshot()).map { names($0).filter { !$0.isEmpty }.joined(separator: " | ") } ?? "nothing"
    }

    /// Through the system, as another app's tap: `XCUIApplication.open` would start the app again.
    private func follow(_ path: String) throws {
        XCUIDevice.shared.system.open(try XCTUnwrap(URL(string: "kettle:/" + path)))
    }

    /// One snapshot a look: asking for elements one by one is a query each.
    private func waitUntil(_ step: Step) -> Bool {
        let ask = XCUIApplication(bundleIdentifier: "com.apple.springboard").buttons["Open"].firstMatch
        let deadline = Date().addingTimeInterval(20)
        while Date() < deadline {
            // iOS asks to notify once ever, over the first workout's count-in, and takes every tap until answered. Looked
            // for first, since a step can land behind it.
            if allow.exists { allow.tap() }
            if let screen = try? app.snapshot(), landed(step, on: screen) { return true }
            if ask.exists { ask.tap() }
            usleep(200_000)
        }
        return false
    }
}

private extension XCUIElementSnapshot {
    func has(_ words: String, selected: Bool = false) -> Bool {
        (label == words && (!selected || isSelected)) || children.contains { $0.has(words, selected: selected) }
    }
}
