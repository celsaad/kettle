import XCTest

/// `scripts/ios-session-check.sh`'s half in the simulator (#776): sessions run for real, their files read as they
/// change. The script plants the library, reads the cues from the system log between the MARKs printed here, and
/// puts everything back. Skipped in every other run, CI's included, for its length.
///
/// The words are English ones, so the app is started in English.
@MainActor
final class SessionCheck: XCTestCase {
    private let app = XCUIApplication()
    private let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")

    /// The app's own folder, which in a simulator any process can read.
    private var data = URL(fileURLWithPath: "/")

    override func setUp() async throws {
        try XCTSkipUnless(
            ProcessInfo.processInfo.environment["SESSION_CHECK"] == "1", "scripts/ios-session-check.sh runs it")
        app.launchArguments = ["-AppleLanguages", "(en)"]
    }

    func testTheCountInsLeave() throws {
        try launch()
        try start("zz-check-rest", running: false)
        app.buttons["End"].firstMatch.tap()
        check("the count-in's End leaves", app.buttons["Settings"].waitForExistence(timeout: 5))
        sleep(4)
        check("leaving the count-in writes nothing", sessions().isEmpty && states().isEmpty)
    }

    /// A HIIT round of 10 s, a hold of 4 s, then an AMRAP's cap of 5 s, which ends it by itself.
    func testTheCues() throws {
        try launch()
        try start("zz-check-cues")
        let started = try XCTUnwrap(field("phaseStartedAt"))
        print("MARK cues \(Int(started))")
        // Work, hold and cap: the 1-round HIIT has no rest after it.
        check("the timers end the workout by themselves", completed(within: 40))
        print("MARK cues-end \(now())")
        check("a finish clears the state file", states().isEmpty)
        app.buttons["Done"].firstMatch.tap()
        check("Done closes the runner", app.buttons["Settings"].waitForExistence(timeout: 5))
    }

    func testSoundsOff() throws {
        try launch(sounds: false)
        try start("zz-check-cues")
        print("MARK quiet \(now() - 4000)")
        sleep(8)
        print("MARK quiet-end \(now())")
    }

    /// Killed on a set and picked up, killed on the rest after it and picked up past its end, then finished by hand.
    func testProcessDeathAndResume() throws {
        try launch()
        try start("zz-check-rest")
        app.terminate()
        app.launch()
        check("a workout killed mid-set is asked about", labelled("Workout interrupted").waitForExistence(timeout: 20))
        app.buttons["Resume"].firstMatch.tap()
        check("Resume lands on the set, paused", labelled("Set 1 of 2").waitForExistence(timeout: 5) && paused())

        // A set has no clock to start again, so logging it is what goes on from here.
        app.buttons["Log set"].firstMatch.tap()
        check("the set's rest starts", until { self.field("stepIndex") == 1 })
        app.terminate()
        // Past the rest's six seconds.
        sleep(7)
        app.launch()
        XCTAssertTrue(app.buttons["Resume"].firstMatch.waitForExistence(timeout: 20))
        app.buttons["Resume"].firstMatch.tap()
        check("Resume lands past a rest that ran out, paused", until { self.field("stepIndex") == 2 } && paused())
        let rested = read(sessions().first)
        check("the rest is logged at its length", rested.contains("rest_taken_sec: 6\n"), rested)
        app.buttons["Log set"].firstMatch.tap()
        XCTAssertTrue(completed(within: 15))
        app.buttons["Done"].firstMatch.tap()
        let written = read(sessions().first)
        check(
            "the finished session has both sets and its end",
            written.components(separatedBy: "reps: 5").count == 3 && written.contains("ended_at: 20"), written)
    }

    func testProcessDeathAndFinish() throws {
        try launch()
        try start("zz-check-rest")
        app.terminate()
        app.launch()
        XCTAssertTrue(app.buttons["Finish"].firstMatch.waitForExistence(timeout: 20))
        app.buttons["Finish"].firstMatch.tap()
        check("the prompt's Finish clears the state file", until { self.states().isEmpty })
        check("the prompt's Finish stamps the end", read(sessions().first).contains("ended_at: 20"))
        app.terminate()
        app.launch()
        check(
            "the next launch asks nothing",
            app.buttons["Settings"].waitForExistence(timeout: 20) && !labelled("Workout interrupted").exists)
    }

    /// Away for longer than the rest, which goes on without the app and without a sound.
    func testAwayAndBack() throws {
        try launch()
        try start("zz-check-rest")
        app.buttons["Log set"].firstMatch.tap()
        XCTAssertTrue(until { self.field("stepIndex") == 1 })
        goHome()
        sleep(1)
        print("MARK away \(now())")
        sleep(8)
        check("nothing runs while the app is away", field("stepIndex") == 1)
        app.activate()
        check("the way back finds the rest over", until { self.field("stepIndex") == 2 })
        let rested = read(sessions().first)
        check("the rest ends at its length, not the return", rested.contains("rest_taken_sec: 6\n"), rested)
        sleep(1)
        print("MARK away-end \(now())")
        try end()
    }

    /// What iOS shows for a workout left on its rest: the rest's end, then, past the limit, that it ended.
    func testTheAlertsAndAForgottenWorkout() throws {
        app.launchArguments += ["-idleSeconds", "8"]
        try launch()
        try start("zz-check-rest")
        app.buttons["Log set"].firstMatch.tap()
        XCTAssertTrue(until { self.field("stepIndex") == 1 })
        goHome()
        check("a rest's end is told while away", banner("Rest complete").waitForExistence(timeout: 10))
        check("a forgotten workout's end is told", banner("Workout ended").waitForExistence(timeout: 14))
        app.activate()
        check("the way back finds it over", completed(within: 10))
        let left = read(sessions().first)
        check("it ended at the rest's end, with nothing for the next set", endedAfterRest(left), left)
        check("nothing is left to resume", states().isEmpty)
        app.buttons["Done"].firstMatch.tap()

        // iOS closed the app meanwhile: the next launch ends it, and doesn't ask.
        try clear()
        try start("zz-check-rest")
        app.buttons["Log set"].firstMatch.tap()
        XCTAssertTrue(until { self.field("stepIndex") == 1 })
        goHome()
        sleep(1)
        app.terminate()
        check("the alerts come with the app closed", banner("Workout ended").waitForExistence(timeout: 20))
        app.launch()
        check(
            "a launch past the limit asks nothing",
            app.buttons["Settings"].waitForExistence(timeout: 20) && !labelled("Workout interrupted").exists)
        let closed = read(sessions().first)
        check("and has ended it at the rest's end", states().isEmpty && endedAfterRest(closed), closed)
    }

    /// Back before the rest is over, and killed on it: neither leaves an alert behind to come later.
    func testNoAlertComesAfterAReturn() throws {
        try launch()
        try start("zz-check-rest")
        app.buttons["Log set"].firstMatch.tap()
        XCTAssertTrue(until { self.field("stepIndex") == 1 })
        goHome()
        sleep(1)
        app.activate()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 10))
        try end()
        // Off the screen again, or iOS wouldn't show one anyway.
        goHome()
        check("a workout finished after a return is told nothing more", !banner("Rest complete").waitForExistence(timeout: 8))
    }

    /// iOS takes the speaker as the app leaves, and never says it is free again.
    func testSoundAfterAReturn() throws {
        try launch()
        try start("zz-check-rest")
        goHome()
        sleep(2)
        app.activate()
        XCTAssertTrue(app.buttons["Log set"].firstMatch.waitForExistence(timeout: 10))
        print("MARK back \(now())")
        app.buttons["Log set"].firstMatch.tap()
        check("the rest runs after a return", until(15) { self.field("stepIndex") == 2 })
        print("MARK back-end \(now())")
        try end()
    }

    // MARK: - Driving

    private func launch(sounds: Bool = true) throws {
        // Opened first: installing it, which the first test does, moves its folder.
        app.launch()
        app.terminate()
        data = URL(fileURLWithPath: "/")
        try clear()
        try write(sounds: sounds)
        app.launch()
        XCTAssertTrue(app.buttons["Settings"].waitForExistence(timeout: 60), "Today never opened")
    }

    private func clear() throws {
        for file in try contents(folder("Documents/exercise-tracker/sessions")) + states() {
            try FileManager.default.removeItem(at: file)
        }
    }

    /// The Home Screen's own, which is iOS showing it and not Kettle saying it would.
    private func banner(_ words: String) -> XCUIElement {
        springboard.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch
    }

    /// Ended by itself on the second set, whose six-second rest was the last thing to happen.
    private func endedAfterRest(_ session: String) -> Bool {
        session.contains("rest_taken_sec: 6\n") && session.contains("ended_at: 20")
            && session.components(separatedBy: "reps: 5").count == 2
    }

    /// By its link, as Today's own list would.
    private func start(_ workout: String, running: Bool = true) throws {
        XCUIDevice.shared.system.open(try XCTUnwrap(URL(string: "kettle://session?workoutId=\(workout)")))
        let ask = springboard.buttons["Open"].firstMatch
        // iOS asks once ever, over the first count-in.
        let allow = springboard.buttons["Allow"].firstMatch
        let counting = labelled("Get ready")
        XCTAssertTrue(until(20) {
            if ask.exists { ask.tap() }
            if allow.exists { allow.tap() }
            return counting.exists || !self.states().isEmpty
        }, "\(workout) didn't open")
        if running {
            XCTAssertTrue(until {
                if allow.exists { allow.tap() }
                return !self.states().isEmpty
            }, "\(workout) didn't start")
        }
    }

    private func goHome() {
        XCUIDevice.shared.press(.home)
        XCTAssertTrue(app.wait(for: .runningBackground, timeout: 10) || app.state == .runningBackgroundSuspended)
    }

    private func end() throws {
        app.buttons["End"].firstMatch.tap()
        let save = app.buttons["Save and end"].firstMatch
        XCTAssertTrue(save.waitForExistence(timeout: 5))
        sleep(1)
        save.tap()
        XCTAssertTrue(completed(within: 5))
        app.buttons["Done"].firstMatch.tap()
    }

    /// By its heading: a hold has a Done of its own.
    private func completed(within seconds: TimeInterval) -> Bool {
        labelled("Workout complete").waitForExistence(timeout: seconds)
    }

    /// Printed for the script, and failed here too, the rest of the run going on.
    private func check(_ what: String, _ passed: Bool, _ saw: String = "") {
        print("\(passed ? "PASS" : "FAIL") \(what)")
        XCTAssertTrue(passed, "\(what) \(saw)")
    }

    private func until(_ seconds: TimeInterval = 10, _ condition: () -> Bool) -> Bool {
        let deadline = Date().addingTimeInterval(seconds)
        while Date() < deadline {
            if condition() { return true }
            usleep(100_000)
        }
        return false
    }

    private func labelled(_ words: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS[c] %@", words)).firstMatch
    }

    private func now() -> Int { Int(Date().timeIntervalSince1970 * 1000) }

    // MARK: - The app's files

    private func states() -> [URL] {
        ((try? contents(folder("Library/Application Support/runner"))) ?? []).filter { $0.pathExtension == "json" }
    }

    private func sessions() -> [URL] { (try? contents(folder("Documents/exercise-tracker/sessions"))) ?? [] }

    private func read(_ file: URL?) -> String { file.flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? "" }

    private func field(_ name: String) -> Double? {
        let json = try? JSONSerialization.jsonObject(with: Data(read(states().first).utf8)) as? [String: Any]
        return json?[name] as? Double
    }

    private func paused() -> Bool { until { self.field("pausedAt") != nil } }

    private func write(sounds: Bool) throws {
        let preferences = """
            {"unitSystem":"metric","themePreference":"system","restDayReminder":false,"sessionSounds":\(sounds),\
            "backupFolderUri":null,"idleEndMinutes":0}
            """
        try preferences.write(
            to: folder("Documents/exercise-tracker/preferences.json"), atomically: true, encoding: .utf8)
    }

    private func contents(_ folder: URL) throws -> [URL] {
        guard FileManager.default.fileExists(atPath: folder.path) else { return [] }
        return try FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)
    }

    /// Found by the simulator's own record of whose folder is whose: installing the app can move it.
    private func folder(_ path: String) throws -> URL {
        if data.path == "/" {
            let all = URL(fileURLWithPath: NSHomeDirectory()).deletingLastPathComponent()
            data = try XCTUnwrap(contents(all).first {
                let record = NSDictionary(
                    contentsOf: $0.appendingPathComponent(".com.apple.mobile_container_manager.metadata.plist"))
                return record?["MCMMetadataIdentifier"] as? String == "com.casco.kettle.dev"
            }, "Kettle isn't installed")
        }
        return data.appendingPathComponent(path)
    }
}
