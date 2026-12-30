import XCTest

/// What CI asks of the app itself: that it opens on a phone, has a library to show, and speaks the reader's
/// language. Everything under it has tests of its own, and driving every screen is a script run by hand.
@MainActor
final class LaunchTest: XCTestCase {
    func testOpensOnTheSeededLibrary() {
        // The first workout of the seed's program. Its name is the same in every language.
        XCTAssertTrue(open(languages: "(en)").shows("Foundations · Push"), "Today doesn't show the seed's first workout")
    }

    /// The phone's first language is one Kettle hasn't got: iOS resolves its second, and the strings follow (#742).
    func testSpeaksTheFirstLanguageItHas() {
        XCTAssertTrue(open(languages: "(fr, pt-BR)").shows("Hoje"), "Today isn't in Portuguese")
    }

    private func open(languages: String) -> XCUIApplication {
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", languages]
        app.launch()
        return app
    }
}

@MainActor
private extension XCUIApplication {
    /// A cold simulator on a loaded CI runner can take most of the minute.
    func shows(_ words: String) -> Bool {
        let found = descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", words))
        return found.firstMatch.waitForExistence(timeout: 60)
    }
}
