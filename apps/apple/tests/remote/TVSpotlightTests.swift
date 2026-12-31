import XCTest

/// Spotlight with the remote: what plays, what moves, and what doesn't without a press.
@MainActor
final class TVSpotlightTests: XCTestCase {
    /// Where the cards of the row in its place are.
    private let top: CGFloat = 668

    override func setUp() async throws { continueAfterFailure = false }

    private func live(_ index: Int) -> String { "live " + key(index) }

    /// A card in one of the rows of categories, of which the first is 1.
    private func below(_ row: Int, _ index: Int = 0) -> String {
        let names = ["sandbox worlds", "just chatting", "slow travel", "night drive", "field works"]
        return "category:\(names[row - 1]) " + key(row * 100 + index)
    }

    private func key(_ number: Int) -> String { "\(number % 3 == 2 ? "KICK" : "TWITCH"):channel\(number)" }

    private func expectPick(_ name: String, _ remote: Remote, line: UInt = #line) {
        XCTAssert(remote.wait { remote.spot("pick").label == name }, remote.spot("pick").label, line: line)
    }

    func testOpensOnWatchAndOnePressPlays() {
        let remote = Remote.spotlight()
        XCTAssertEqual(remote.spot("watch").label, "Watch Channel0")
        remote.press(.select, to: "picture")
        remote.press(.menu, to: "watch")
    }

    func testDownGoesIntoTheRowAndAPressPlaysThatCard() {
        let remote = Remote.spotlight()
        remote.press(.down, to: live(0))
        remote.press(.right, to: live(1))
        remote.press(.right, to: live(2))
        expectPick("Channel2", remote)
        remote.press(.select, to: "picture")
        remote.press(.menu, to: live(2))
        remote.press(.up, to: "watch")
        XCTAssertEqual(remote.spot("watch").label, "Watch Channel2")
        remote.press(.down, to: live(2))
    }

    /// Four quick presses pass three channels that never become the big one.
    func testMovingAlongChangesTheBigChannelOnce() {
        let remote = Remote.spotlight()
        remote.press(.down, to: live(0))
        remote.press(.right, times: 4)
        var seen: [String] = []
        _ = remote.wait {
            let name = remote.spot("pick").label
            if seen.last != name { seen.append(name) }
            return name == "Channel4"
        }
        remote.expect(live(4))
        XCTAssertEqual(seen.last, "Channel4")
        XCTAssertLessThanOrEqual(seen.count, 2, "\(seen)")
    }

    func testEachPressDownIsOneRowAndTheRowStaysInItsPlace() {
        let remote = Remote.spotlight()
        remote.press(.down, to: live(0))
        remote.expectTop(of: live(0), at: top)
        for row in 1...5 {
            remote.expectTop(of: below(row), at: top + 496)
            remote.press(.down, to: below(row))
            remote.expectTop(of: below(row), at: top)
            expectPick("Channel\(row * 100)", remote)
        }
        for row in (1...4).reversed() {
            remote.press(.up, to: below(row))
            remote.expectTop(of: below(row), at: top)
        }
        remote.press(.up, to: live(0))
        remote.press(.up, to: "watch")
        remote.expectTop(of: live(0), at: top)
    }

    /// From the lowest letter of a row's name to the edge of the card that is lifted under it, and from Watch to the
    /// highest. Measured in the picture, as the system lifts the card.
    func testTheNameOfARowKeepsClearOfTheChosenCardAndOfWatch() throws {
        let remote = Remote.spotlight()
        for (row, card) in [live(0), below(1), below(2)].enumerated() {
            remote.press(.down, to: card)
            remote.expectTop(of: card, at: top)
            let watch = Int(remote.spot("watch").frame.maxY)
            var name: ClosedRange<Int>?
            var edge = 0
            var before = 0
            XCTAssert(
                remote.wait {
                    guard let picture = Pixels(remote.app.screenshot().image) else { return false }
                    before = edge
                    name = picture.letters(from: watch + 4, to: Int(top) - 22)
                    edge = picture.edge(below: name?.upperBound ?? watch)
                    return edge > 0 && edge == before
                }
            )
            let letters = try XCTUnwrap(name)
            XCTAssert((23...35).contains(edge - letters.upperBound), "\(row): \(edge - letters.upperBound) to the card")
            XCTAssertGreaterThanOrEqual(letters.lowerBound - watch, 40, "\(row): to Watch")
        }
    }

    func testARowGoesToItsLastCardAndBack() {
        let remote = Remote.spotlight()
        remote.press(.down, to: live(0))
        for index in 1..<20 { remote.press(.right, to: live(index)) }
        remote.press(.right)
        remote.expect(live(19))
        remote.expectTop(of: live(19), at: top)
        for index in (0..<19).reversed() { remote.press(.left, to: live(index)) }
        remote.press(.left, toMenu: "Spotlight")
        remote.press(.right, to: live(0))
    }

    func testQuickPressesAndAHeldButtonGetThere() {
        let remote = Remote.spotlight()
        remote.press(.down, times: 4)
        remote.expect(below(3))
        remote.expectTop(of: below(3), at: top)
        XCUIRemote.shared.press(.right, forDuration: 6)
        remote.expect(below(3, 19))
        XCUIRemote.shared.press(.up, forDuration: 3)
        // Above the big channel is the menu.
        remote.expectMenu(on: "Spotlight")
    }

    func testQuickPressesDownAreOneRowEachWhileTheAppIsBusy() {
        let remote = Remote.spotlight("busy")
        remote.press(.down, times: 3)
        remote.expect(below(2))
        remote.expectTop(of: below(2), at: top)
    }

    func testQuickPressesUpAreOneRowEachWhileTheAppIsBusy() {
        let remote = Remote.spotlight("busy")
        remote.press(.down, to: live(0))
        for row in 1...4 {
            remote.press(.down, to: below(row))
            remote.expectTop(of: below(row), at: top)
        }
        remote.press(.up, times: 3)
        remote.expect(below(1))
        remote.expectTop(of: below(1), at: top)
    }

    /// The second press comes while the row still slides down from where Watch is.
    func testTwoQuickPressesUpFromTheSecondRowLandOnWatch() {
        let remote = Remote.spotlight("busy")
        for _ in 0..<3 {
            remote.press(.down, to: live(0))
            remote.press(.down, to: below(1))
            remote.expectTop(of: below(1), at: top)
            remote.press(.up, times: 2)
            remote.expect("watch")
        }
    }

    func testQuickPressesAlongARowAreOneCardEach() {
        for start in ["channels", "busy"] {
            let remote = Remote.spotlight(start)
            remote.press(.down, to: live(0))
            remote.press(.right, times: 10)
            remote.expect(live(10))
            remote.press(.left, times: 6)
            remote.expect(live(4))
            remote.press(.left, times: 4)
            remote.expect(live(0))
        }
    }

    func testNothingChangesWithoutAPressButTheNumbers() {
        let remote = Remote.spotlight()
        remote.press(.down, to: live(0))
        remote.press(.right, to: live(1))
        expectPick("Channel1", remote)
        let numbers = remote.spot("pick numbers").label
        remote.press(.playPause)
        XCTAssert(remote.wait { remote.spot("pick numbers").label != numbers }, "Nothing changed")
        RunLoop.current.run(until: Date(timeIntervalSinceNow: 3))
        XCTAssertEqual(remote.spot("pick").label, "Channel1")
        remote.expect(live(1))
        remote.expectTop(of: live(1), at: top)
    }

    func testGoToChannelIsSkipped() {
        let remote = Remote.spotlight()
        remote.press(.right)
        remote.press(.right)
        remote.expect("watch")
        remote.press(.up, toMenu: "Spotlight")
        remote.press(.right, to: "watch")
        remote.press(.left, toMenu: "Spotlight")
        remote.press(.right, to: "watch")
    }

    func testMenuOpensFromFarDownAndLeadsBackToTheSameCard() {
        let remote = Remote.spotlight()
        remote.press(.down, to: live(0))
        remote.press(.right, to: live(1))
        for row in 1...5 { remote.press(.down, to: below(row)) }
        remote.press(.menu, toMenu: "Spotlight")
        remote.press(.right, to: below(5))
        remote.expectTop(of: below(5), at: top)
        remote.press(.menu, toMenu: "Spotlight")
        XCTAssertEqual(remote.app.state, .runningForeground)
        remote.press(.menu)
        remote.expectToLeaveTheApp()
    }

    func testTheOneInItsPlaceHasTheFocusWhenTheCardHasGone() {
        let remote = Remote.spotlight("leaving")
        remote.press(.down, to: live(0))
        remote.press(.right, to: live(1))
        remote.press(.select, to: "picture")
        remote.press(.menu, to: live(2))
        expectPick("Channel2", remote)
    }

    func testARowOnItsWayWaitsWithTheFocus() {
        let remote = Remote.spotlight("slowRows")
        remote.press(.down, to: live(0))
        remote.press(.down, to: "category:sandbox worlds loading")
        remote.press(.down, to: "category:just chatting loading")
        remote.press(.up, to: "category:sandbox worlds loading")
        remote.press(.playPause, to: below(1))
        remote.expectTop(of: below(1), at: top)
    }

    func testARowThatArrivesTogetherWithTheFocusKeepsIt() {
        let remote = Remote.spotlight("rowsAtTheFocus")
        remote.press(.down, to: live(0))
        for row in 1...5 {
            remote.press(.down, to: below(row))
            remote.expectTop(of: below(row), at: top)
        }
    }

    /// Rows that have gone by get their channels while the list still slides.
    func testTheRowsCanBeSeenWhenTheyArriveOnTheWay() {
        let remote = Remote.spotlight("lateRows")
        // Long enough for the last row on a slow machine too. There it has nowhere left to go.
        XCUIRemote.shared.press(.down, forDuration: 3)
        remote.expect(below(5))
        remote.expectTop(of: below(5), at: top)
        remote.expectDrawn(below(5))
        remote.press(.up, to: below(4))
        remote.expectTop(of: below(4), at: top)
        remote.expectDrawn(below(4))
    }

    func testWhatStandsInsteadOfTheChannelsHasTheFocus() {
        for (start, spot) in [("loading", "loading"), ("offline", "answer"), ("quiet", "answer")] {
            let remote = Remote.spotlight(start, on: spot)
            remote.press(start == "loading" ? .playPause : .select, to: "watch")
        }
    }

    func testEachPageIsAsItWasLeft() {
        let remote = Remote.spotlight()
        remote.press(.down, to: live(0))
        remote.press(.right, to: live(1))
        remote.press(.left, to: live(0))
        remote.press(.left, toMenu: "Spotlight")
        remote.press(.down, toMenu: "Following")
        remote.press(.down, toMenu: "Browse")
        remote.press(.select, to: card(0))
        remote.press(.left, toMenu: "Browse")
        remote.press(.up, toMenu: "Following")
        remote.press(.up, toMenu: "Spotlight")
        remote.press(.select, to: live(0))
    }
}
