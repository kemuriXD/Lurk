import XCTest

/// Something always has the focus, only what works can have it, and nothing but the viewer moves it.
@MainActor
final class TVFocusTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }

    func testEveryPageOpensWithTheFocusOnSomething() {
        _ = Remote("channels", on: card(0))
        _ = Remote("oneDown", on: card(0))
        _ = Remote("loading", on: "loading")
        _ = Remote("offline", on: "answer")
        _ = Remote("quiet", on: "answer")
    }

    func testTheFocusFollowsWhatComesInItsPlace() {
        for start in ["loading", "offline"] {
            let remote = Remote(start, on: start == "loading" ? "loading" : "answer")
            remote.press(.playPause, to: card(0))
        }
        let remote = Remote("quiet", on: "answer")
        remote.press(.select, to: card(0))
        XCTAssert(remote.spot("filter Twitch").isSelected)
    }

    func testTheMenuOpensOnTheCurrentPlaceAndSkipsWhatIsNotReady() {
        let remote = Remote("channels", on: card(0))
        remote.press(.left, to: "menu Browse")
        remote.press(.down)
        remote.expect("menu Browse")
        remote.press(.up, to: "menu Following")
        remote.press(.up, to: "menu Spotlight")
        remote.press(.up)
        remote.expect("menu Spotlight")
        remote.press(.right, to: card(0))
        // Not on Spotlight, where the menu was left.
        remote.press(.left, to: "menu Browse")
    }

    func testTheMenuOpensFromFarDownAndLeadsBackToTheSameCard() {
        let remote = Remote("channels", on: card(0))
        remote.press(.down, times: 6)
        remote.expect(card(24))
        remote.press(.left, to: "menu Browse")
        remote.press(.right, to: card(24))
        remote.expectTop(of: card(24), at: 184)
    }

    func testFollowingHasTheFocusOnItsOneButton() {
        let remote = Remote("channels", on: card(0))
        remote.press(.left, to: "menu Browse")
        remote.press(.up, to: "menu Following")
        remote.press(.select, to: "browse")
        // Signing in comes later.
        remote.press(.left, to: "menu Following")
        remote.press(.right, to: "browse")
        remote.press(.select, to: card(0))
    }

    func testTheFiltersAreAboveTheFirstRowAndKeepTheFocus() {
        let remote = Remote("channels", on: card(0))
        remote.press(.right, times: 3)
        remote.expect(card(3))
        remote.press(.up)
        XCTAssert(remote.wait { remote.focused.hasPrefix("filter") }, remote.focused)
        while remote.focused != "filter Kick" { remote.press(.right) }
        remote.press(.select)
        XCTAssert(remote.wait { remote.spot("filter Kick").isSelected })
        remote.expect("filter Kick")
        remote.press(.left, to: "filter Twitch")
        remote.press(.left, to: "filter All")
        remote.press(.left, to: "live channels")
        // Categories come later.
        remote.press(.left, to: "menu Browse")
    }

    func testARefreshOfEveryNumberLeavesTheFocusWhereItIs() {
        let remote = Remote("channels", on: card(0))
        remote.press(.down, times: 2)
        remote.press(.right, to: card(9))
        let before = remote.spot(card(9)).label
        remote.press(.playPause)
        XCTAssert(remote.wait { remote.spot(card(9)).label != before }, "Nothing changed")
        remote.expect(card(9))
        remote.expectTop(of: card(9), at: 184)
        remote.press(.right, to: card(10))
    }
}
