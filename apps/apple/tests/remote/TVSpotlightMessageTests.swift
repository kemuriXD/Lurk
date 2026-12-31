import XCTest

/// The message over Spotlight that one service isn't responding, with the remote.
@MainActor
final class TVSpotlightMessageTests: XCTestCase {
    private let first = "live TWITCH:channel0"

    override func setUp() async throws { continueAfterFailure = false }

    func testTryAgainIsBetweenWatchAndTheMenu() {
        let remote = Remote.spotlight("oneDown")
        // Right after the page has opened.
        remote.press(.down, to: first)
        remote.press(.up, to: "watch")
        XCTAssert(remote.app.staticTexts["Kick isn't responding"].exists)
        remote.press(.up, to: "try again")
        remote.press(.down, to: "watch")
        remote.press(.up, to: "try again")
        remote.press(.up, toMenu: "Spotlight")
        remote.press(.right, to: "try again")
        remote.press(.left, toMenu: "Spotlight")
        remote.press(.right, to: "try again")
        remote.press(.select, to: "watch")
        XCTAssertFalse(remote.spot("try again").exists)
        remote.press(.up, toMenu: "Spotlight")
    }

    /// The first row arrives after the ones below it.
    func testAfterNothingAnsweredTheFocusIsWhereItCanBeSeen() {
        let remote = Remote.spotlight("downAtFirst", on: "answer")
        remote.press(.select, to: "watch")
        XCTAssert(remote.wait { remote.app.staticTexts["Live now"].exists }, "The first row is not there")
        RunLoop.current.run(until: Date(timeIntervalSinceNow: 1))
        remote.expect("watch")
        remote.expectDrawn("watch")
        remote.press(.down, to: first)
        remote.expectDrawn(first)
    }

    func testFailingAgainKeepsTheFocusOnTryAgain() {
        let remote = Remote.spotlight("staysDown")
        remote.press(.up, to: "try again")
        remote.press(.select, times: 2)
        RunLoop.current.run(until: Date(timeIntervalSinceNow: 1))
        remote.expect("try again")
    }
}
