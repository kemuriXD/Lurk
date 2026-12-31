import XCTest

/// Back opens the menu from anywhere, and only from there leads out of the app.
@MainActor
final class TVBackTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }

    func testMenuOpensFromFarDownThenLeavesTheApp() {
        let remote = Remote("channels", on: card(0))
        remote.press(.right, to: card(1))
        for row in 1...10 { remote.press(.down, to: card(row * 3 + 1)) }
        remote.press(.menu, toMenu: "Browse")
        remote.expectTop(of: card(31), at: 72)
        remote.press(.right, to: card(31))
        // The second time it is no longer the first menu of this start.
        remote.press(.down, to: card(34))
        remote.press(.menu, toMenu: "Browse")
        XCTAssertEqual(remote.app.state, .runningForeground)
        remote.press(.menu)
        remote.expectToLeaveTheApp()
    }

    func testFromAPageWithoutAListBackGoesToTheMenu() {
        let remote = Remote("offline", on: "answer")
        remote.press(.menu, toMenu: "Browse")
        remote.press(.up, toMenu: "Following")
        remote.press(.select, to: "browse")
        remote.press(.menu, toMenu: "Following")
        remote.press(.menu)
        remote.expectToLeaveTheApp()
    }

    func testAfterAStreamTheFocusIsOnItsCardAndOnePressOpensTheMenu() {
        let remote = Remote("channels", on: card(0))
        remote.press(.down, times: 3)
        remote.press(.right, to: card(10))
        remote.press(.select, to: "picture")
        remote.press(.menu, to: card(10))
        remote.expectTop(of: card(10), at: 72)
        remote.press(.menu, toMenu: "Browse")
        remote.press(.right, to: card(10))
        // Unlike the first, this one plays, and Back first takes its controls away.
        remote.press(.select, to: "play or pause")
        remote.press(.menu, to: "picture")
        remote.press(.menu, to: card(10))
        remote.press(.menu, toMenu: "Browse")
    }

    func testWhenTheCardHasGoneTheOneInItsPlaceHasTheFocus() {
        let remote = Remote("leaving", on: card(0))
        remote.press(.down, times: 3)
        remote.press(.right, to: card(10))
        remote.press(.select, to: "picture")
        remote.press(.menu, to: card(11))
        remote.expectTop(of: card(11), at: 72)
        XCTAssertFalse(remote.spot(card(10)).exists)
    }
}
