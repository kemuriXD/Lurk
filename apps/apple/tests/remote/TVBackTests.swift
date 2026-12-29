import XCTest

/// Back goes to the first row, then to the menu, and only from there out of the app.
@MainActor
final class TVBackTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }

    func testFromFarDownBackGoesUpThenToTheMenuThenOut() {
        let remote = Remote("channels", on: card(0))
        remote.press(.right, to: card(1))
        for row in 1...20 { remote.press(.down, to: card(row * 4 + 1)) }
        remote.press(.menu, to: card(1))
        remote.expectTop(of: card(1), at: 184)
        XCTAssertEqual(remote.app.state, .runningForeground)
        remote.press(.menu, to: "menu Browse")
        XCTAssertEqual(remote.app.state, .runningForeground)
        remote.press(.menu)
        XCTAssert(remote.wait { remote.app.state != .runningForeground }, "The app is still there")
    }

    func testFromAPageWithoutAListBackGoesToTheMenu() {
        let remote = Remote("offline", on: "answer")
        remote.press(.menu, to: "menu Browse")
        remote.press(.up, to: "menu Following")
        remote.press(.select, to: "browse")
        remote.press(.menu, to: "menu Following")
        remote.press(.menu)
        XCTAssert(remote.wait { remote.app.state != .runningForeground }, "The app is still there")
    }

    func testAfterAStreamTheFocusIsOnItsCard() {
        let remote = Remote("channels", on: card(0))
        remote.press(.down, times: 3)
        remote.press(.right, to: card(13))
        remote.press(.select, to: "picture")
        remote.press(.menu, to: card(13))
        remote.expectTop(of: card(13), at: 184)
    }

    func testWhenTheCardHasGoneTheOneInItsPlaceHasTheFocus() {
        let remote = Remote("leaving", on: card(0))
        remote.press(.down, times: 3)
        remote.press(.right, to: card(13))
        remote.press(.select, to: "picture")
        remote.press(.menu, to: card(14))
        remote.expectTop(of: card(14), at: 184)
        XCTAssertFalse(remote.spot(card(13)).exists)
    }
}
