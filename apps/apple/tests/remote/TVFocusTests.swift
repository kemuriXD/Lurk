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
        XCTAssertEqual(remote.spot("filter").label, "Twitch")
    }

    func testTheMenuOpensOnTheCurrentPlaceAndHasWhatWorks() {
        let remote = Remote("channels", on: card(0))
        remote.press(.left, toMenu: "Browse")
        remote.press(.down)
        remote.expectMenu(on: "Browse")
        remote.press(.up, toMenu: "Following")
        remote.press(.up, toMenu: "Spotlight")
        remote.press(.up)
        remote.expectMenu(on: "Spotlight")
        remote.press(.right, to: card(0))
        // Not on Spotlight, where the menu was left.
        remote.press(.left, toMenu: "Browse")
    }

    func testTheMenuOpensFromFarDownAndLeadsBackToTheSameCard() {
        let remote = Remote("channels", on: card(0))
        remote.press(.down, times: 6)
        remote.expect(card(18))
        remote.press(.left, toMenu: "Browse")
        remote.press(.right, to: card(18))
        remote.expectTop(of: card(18), at: 72)
    }

    func testLeftFromTheSecondColumnGoesToTheFirstCardAndOnlyThenToTheMenu() {
        let remote = Remote("channels", on: card(0))
        remote.press(.down, times: 4)
        remote.press(.right, to: card(13))
        remote.press(.left, to: card(12))
        RunLoop.current.run(until: Date(timeIntervalSinceNow: 1))
        remote.expect(card(12))
        remote.press(.left, toMenu: "Browse")
    }

    func testFollowingHasTheFocusOnItsOneButton() {
        let remote = Remote("channels", on: card(0))
        remote.press(.left, toMenu: "Browse")
        remote.press(.up, toMenu: "Following")
        remote.press(.select, to: "browse")
        // Signing in comes later.
        remote.press(.left, toMenu: "Following")
        remote.press(.right, to: "browse")
        remote.press(.select, to: card(0))
    }

    func testAboveEachColumnIsWhatIsDrawnThere() {
        let remote = Remote("channels", on: card(0))
        remote.press(.right, to: card(1))
        remote.press(.up, to: "live channels")
        remote.press(.down, to: card(1))
        remote.press(.right, to: card(2))
        remote.press(.up, to: "filter")
        // Categories come later.
        remote.press(.left, to: "live channels")
        remote.press(.left, toMenu: "Browse")
        remote.press(.right, to: "live channels")
        remote.press(.down, to: card(1))
        remote.press(.left, to: card(0))
        remote.press(.up, toMenu: "Browse")
        remote.press(.right, to: card(0))
        remote.press(.up, toMenu: "Browse")
    }

    /// The first Kick channel is in the third row of all: the list doesn't open there.
    func testAnotherFilterOpensAtItsFirstChannelAndKeepsTheFocus() {
        let remote = Remote("kickLater", on: card(0))
        remote.press(.right, times: 2)
        remote.expect(card(3))
        remote.press(.up, to: "filter")
        choose("Kick", in: remote)
        remote.expect("filter")
        XCTAssertEqual(remote.spot("filter").label, "Kick")
        remote.expectTop(of: card(8), at: 200)
        choose("All", in: remote)
        remote.expect("filter")
        remote.expectTop(of: card(0), at: 200)
        remote.expectTop(of: card(4), at: 200 + 452)
        remote.press(.menu, toMenu: "Browse")
        remote.press(.right, to: "filter")
    }

    /// While the menu still fades in.
    func testAPressRightAfterTheMenuHasOpenedCounts() {
        let remote = Remote("channels", on: card(0))
        let before = remote.menusOpened
        remote.press(.left)
        XCTAssert(remote.wait(for: 60) { remote.menusOpened > before }, "The press is lost")
        remote.press(.up, toMenu: "Following")
    }

    /// Its choices take a moment to close, and nothing on the page has the focus until they have.
    func testBackWhileTheFilterClosesOpensTheMenu() {
        for back in 1...2 {
            let remote = Remote("channels", on: card(0))
            remote.press(.right, times: 2)
            remote.press(.up, to: "filter")
            if back == 1 {
                choose("Kick", in: remote)
            } else {
                // The first press closes the choices.
                remote.press(.select, toMenu: "All")
                remote.press(.menu)
            }
            remote.press(.menu, toMenu: "Browse")
            remote.press(.right, to: "filter")
            XCTAssertEqual(remote.spot("filter").label, back == 1 ? "Kick" : "Twitch and Kick")
        }
    }

    /// Opens the filter's menu and goes down to `name`. The system always starts on its first line.
    private func choose(_ name: String, in remote: Remote) {
        remote.press(.select, toMenu: "All")
        for next in ["Twitch", "Kick"] where name != "All" {
            remote.press(.down, toMenu: next)
            if next == name { break }
        }
        remote.press(.select)
    }

    func testTryAgainIsAboveEveryColumnAndTheMessageLeavesTheFocusOnTheFirstCard() {
        let remote = Remote("oneDown", on: card(0))
        remote.expectTop(of: card(0), at: 288)
        for index in [0, 1, 3] {
            if index > 0 { remote.press(.right, to: card(index)) }
            remote.press(.up, to: "try again")
            remote.press(.down)
            XCTAssert(remote.wait { remote.focused.hasPrefix("card") }, remote.focused)
            while remote.focused != card(index) { remote.press(remote.focused > card(index) ? .left : .right) }
        }
        remote.press(.up, to: "try again")
        remote.press(.up, to: "live channels")
        remote.press(.down, to: "try again")
        remote.press(.select, to: card(0))
        remote.expectTop(of: card(0), at: 200)
        XCTAssertFalse(remote.spot("try again").exists)
    }

    func testFailingAgainKeepsTheFocusOnTryAgain() {
        let remote = Remote("staysDown", on: card(0))
        remote.press(.up, to: "try again")
        remote.press(.select, times: 2)
        RunLoop.current.run(until: Date(timeIntervalSinceNow: 1))
        remote.expect("try again")
    }

    func testARefreshOfEveryNumberLeavesTheFocusWhereItIs() {
        let remote = Remote("channels", on: card(0))
        remote.press(.down, times: 2)
        remote.press(.right, to: card(7))
        let before = remote.spot(card(7)).label
        remote.press(.playPause)
        XCTAssert(remote.wait { remote.spot(card(7)).label != before }, "Nothing changed")
        remote.expect(card(7))
        remote.expectTop(of: card(7), at: 72)
        remote.press(.right, to: card(8))
    }

    /// The system makes the picture of the chosen card larger, and the name keeps clear of it.
    func testANameIsAsFarFromItsPictureWithTheFocusAsWithout() {
        let browse = Remote("channels", on: card(0))
        expectSameRoom(browse, aboveLogoAt: 336, from: 480, next: card(1))
        let spotlight = Remote.spotlight()
        spotlight.press(.down, to: "live TWITCH:channel0")
        expectSameRoom(spotlight, aboveLogoAt: 336, from: 920, next: "live TWITCH:channel1")
    }

    private func expectSameRoom(_ remote: Remote, aboveLogoAt column: Int, from line: Int, next: String) {
        func room() -> Int? { Pixels(remote.app.screenshot().image)?.room(aboveLogoAt: column, from: line) }
        XCTAssert(remote.wait { room().map { abs($0 - 19) <= 1 } ?? false }, "With the focus: \(room() ?? -1)")
        remote.press(.right, to: next)
        XCTAssert(remote.wait { room().map { abs($0 - 19) <= 1 } ?? false }, "Without: \(room() ?? -1)")
    }
}
