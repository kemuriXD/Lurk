import XCTest

/// Watching with the remote: opening a stream, its controls, and every way back to the lists.
@MainActor
final class TVWatchTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }

    /// A stream that was opened from the second card.
    private func watching(_ stream: String = "plays", on spot: String = "play or pause") -> Remote {
        let remote = Remote("channels", on: card(0), stream: stream)
        remote.press(.right, to: card(1))
        remote.press(.select, to: spot)
        return remote
    }

    private func tile(_ index: Int) -> String {
        "tile \((900 + index) % 3 == 2 ? "KICK" : "TWITCH"):channel\(900 + index)"
    }

    private func expectLabel(_ label: String, of spot: String, _ remote: Remote, line: UInt = #line) {
        XCTAssert(remote.wait { remote.spot(spot).label == label }, remote.spot(spot).label, line: line)
    }

    private func pause(_ seconds: TimeInterval) {
        RunLoop.current.run(until: Date(timeIntervalSinceNow: seconds))
    }

    func testBackHidesTheControlsAndThenLandsOnTheCard() {
        let remote = watching()
        remote.press(.menu, to: "picture")
        XCTAssertFalse(remote.spot("play or pause").exists)
        remote.press(.menu, to: card(1))
        remote.press(.right, to: card(2))
        XCTAssertEqual(remote.app.state, .runningForeground)
    }

    func testBackRightAfterThePressLeavesToo() {
        let remote = Remote("channels", on: card(0), stream: "plays")
        remote.press(.select)
        remote.press(.menu)
        remote.expect(card(0))
        pause(1)
        remote.expect(card(0))
        XCTAssertEqual(remote.app.state, .runningForeground)
    }

    /// The preview is somewhere else on its way each time, and once it has arrived.
    func testBackAtAnyPointOfTheWayLandsOnTheCard() {
        for wait in [0.05, 0.1, 0.15, 0.2, 0.25, 0.3, 0.5] {
            // From the start each time: only the first stream goes on loading, which leaves nothing else to close.
            let remote = Remote("channels", on: card(0), stream: "waits")
            remote.press(.right, to: card(1))
            remote.press(.select)
            pause(wait)
            remote.press(.menu, to: card(1))
            pause(0.6)
            remote.expect(card(1))
            XCTAssertFalse(remote.spot("picture").exists)
            XCTAssertEqual(remote.app.state, .runningForeground)
            remote.press(.right, to: card(2))
        }
    }

    /// And the way back never keeps the next press waiting.
    func testAPressDuringTheWayBackCounts() {
        let remote = Remote("channels", on: card(0), stream: "waits")
        remote.press(.right, to: card(1))
        remote.press(.select, to: "picture")
        XCUIRemote.shared.press(.menu)
        XCUIRemote.shared.press(.right)
        remote.expect(card(2))
        remote.press(.select, to: "play or pause")
        XCTAssert(remote.spot("channel").label.hasPrefix("Channel2"))
    }

    func testASecondStreamOpensLikeTheFirst() {
        let remote = watching()
        remote.press(.menu, to: "picture")
        remote.press(.menu, to: card(1))
        remote.press(.right, to: card(2))
        remote.press(.select, to: "play or pause")
        XCTAssert(remote.spot("channel").label.hasPrefix("Channel2, Kick"))
    }

    func testTheControlsHideByThemselvesAndTheFirstPressOnlyShowsThem() {
        for button in [XCUIRemote.Button.select, .right, .down, .left, .up] {
            let remote = watching()
            remote.expect("picture")
            remote.press(button, to: "play or pause")
            expectLabel("Pause", of: "play or pause", remote)
            remote.press(.select)
            expectLabel("Play", of: "play or pause", remote)
        }
    }

    func testAHeldMoveThatShowedTheControlsMovesNothing() {
        let remote = watching()
        remote.expect("picture")
        XCUIRemote.shared.press(.right, forDuration: 2)
        remote.expect("play or pause")
        pause(1)
        remote.expect("play or pause")
        remote.press(.right, to: "chat")
        remote.press(.right, to: "switch")
    }

    func testTheFocusComesBackToTheButtonLastUsed() {
        let remote = watching()
        remote.press(.right, to: "chat")
        remote.press(.right, to: "switch")
        remote.press(.menu, to: "picture")
        remote.press(.select, to: "switch")
        XCTAssertFalse(remote.spot(tile(1)).exists)
    }

    func testTheRemotesOwnButtonPausesWithoutTheControls() {
        let remote = watching()
        remote.press(.menu, to: "picture")
        remote.press(.playPause, to: "play or pause")
        expectLabel("Play", of: "play or pause", remote)
        remote.press(.playPause)
        expectLabel("Pause", of: "play or pause", remote)
    }

    func testTwoQuickPressesUndoEachOther() {
        let remote = watching()
        for button in [XCUIRemote.Button.select, .playPause] {
            remote.press(button, times: 2)
            pause(1)
            expectLabel("Pause", of: "play or pause", remote)
            remote.press(button, times: 3)
            pause(1)
            expectLabel("Play", of: "play or pause", remote)
            remote.press(button)
            expectLabel("Pause", of: "play or pause", remote)
        }
    }

    func testWhatIsNotReadyIsSkippedAlsoWhilePaused() {
        let remote = watching()
        remote.press(.right, to: "chat")
        remote.press(.right, to: "switch")
        remote.press(.right)
        remote.expect("switch")
        remote.press(.left, to: "chat")
        remote.press(.left, to: "play or pause")
        remote.press(.left)
        remote.expect("play or pause")
        remote.press(.select)
        expectLabel("Play", of: "play or pause", remote)
        XCTAssertFalse(remote.spot("back to live").exists)
        remote.press(.right, to: "chat")
        remote.press(.right, to: "switch")
    }

    func testAnotherChannelCanBeSwitchedToAndBackStillLandsOnTheCard() {
        let remote = watching()
        remote.press(.right, to: "chat")
        remote.press(.right, to: "switch")
        remote.press(.select, to: tile(1))
        remote.press(.left)
        remote.expect(tile(1))
        for index in 2...4 { remote.press(.right, to: tile(index)) }
        remote.press(.right)
        remote.expect(tile(4))
        remote.press(.menu, to: "switch")
        remote.press(.select, to: tile(1))
        remote.press(.right, to: tile(2))
        remote.press(.select, to: "switch")
        XCTAssert(remote.spot("channel").label.hasPrefix("Channel902"))
        remote.press(.menu, to: "picture")
        remote.press(.menu, to: card(1))
    }

    /// White shows further out than the tile is large.
    func testTheChosenTileIsLifted() {
        let remote = watching()
        remote.press(.right, to: "chat")
        remote.press(.right, to: "switch")
        remote.press(.select, to: tile(1))
        for index in 1...2 {
            if index > 1 { remote.press(.right, to: tile(index)) }
            let left = 80 + (index - 1) * 438
            XCTAssert(remote.wait { Pixels(remote.app.screenshot().image).map { $0[left - 4, 964] > 200 } ?? false })
        }
    }

    func testTilesThatAreStillComingTakeTheFocusWhenTheyAreThere() {
        let remote = watching("slowOthers")
        remote.press(.right, to: "chat")
        remote.press(.right, to: "switch")
        remote.press(.select, to: "picture")
        remote.press(.right)
        remote.expect(tile(1))
    }

    func testAStreamThatReconnectsCanBeReloaded() {
        let remote = watching("breaks", on: "answer")
        remote.press(.down)
        remote.expect("answer")
        remote.press(.select, to: "play or pause")
    }

    func testAStreamThatWontPlayCanBeTriedAgainOrLeftForAnother() {
        let remote = watching("wontPlay", on: "answer")
        // They come a moment after the message.
        XCTAssert(remote.wait { remote.spot(tile(1)).exists })
        remote.press(.down, to: tile(1))
        remote.press(.right, to: tile(2))
        remote.press(.up, to: "answer")
        remote.press(.down, to: tile(2))
        remote.press(.select, to: "play or pause")
        XCTAssert(remote.spot("channel").label.hasPrefix("Channel902"))

        let again = watching("wontPlay", on: "answer")
        again.press(.select, to: "play or pause")
        XCTAssert(again.spot("channel").label.hasPrefix("Channel1,"))
        again.press(.menu, to: "picture")
        again.press(.menu, to: card(1))
    }

    func testAfterTheEndTheFocusStartsOnTheFirstTile() {
        let remote = watching("ends", on: tile(1))
        remote.press(.up)
        remote.expect(tile(1))
        remote.press(.menu, to: card(1))
    }

    func testFromSpotlightBackLandsOnWhatOpenedIt() {
        let remote = Remote("channels", on: card(0), stream: "plays")
        remote.press(.left, toMenu: "Browse")
        remote.press(.up, toMenu: "Following")
        remote.press(.up, toMenu: "Spotlight")
        remote.press(.select, to: "watch")
        remote.press(.select, to: "play or pause")
        remote.press(.menu, to: "picture")
        remote.press(.menu, to: "watch")
        remote.press(.down)
        XCTAssert(remote.wait { remote.focused.hasPrefix("live ") }, remote.focused)
        let row = remote.focused
        remote.press(.right)
        XCTAssert(remote.wait { remote.focused.hasPrefix("live ") && remote.focused != row }, remote.focused)
        let opened = remote.focused
        remote.press(.select, to: "play or pause")
        remote.press(.menu, to: "picture")
        remote.press(.menu, to: opened)
    }

    func testLeavingTheAppPausesAndComingBackPlaysOn() {
        let remote = watching()
        remote.press(.home)
        XCTAssert(remote.wait { remote.app.state != .runningForeground })
        pause(1)
        remote.app.activate()
        remote.expect("play or pause")
        expectLabel("Pause", of: "play or pause", remote)
        remote.press(.select)
        expectLabel("Play", of: "play or pause", remote)
        remote.press(.home)
        XCTAssert(remote.wait { remote.app.state != .runningForeground })
        pause(1)
        remote.app.activate()
        remote.expect("play or pause")
        pause(1)
        expectLabel("Play", of: "play or pause", remote)
    }

    func testComingBackAfterALongerTimeLeavesItPaused() {
        let remote = watching()
        remote.press(.home)
        XCTAssert(remote.wait { remote.app.state != .runningForeground })
        pause(32)
        remote.app.activate()
        remote.expect("play or pause")
        pause(1)
        expectLabel("Play", of: "play or pause", remote)
        remote.press(.select)
        expectLabel("Pause", of: "play or pause", remote)
    }
}

/// Back to live, which comes and goes by itself.
extension TVWatchTests {
    func testChatGoesAndComesBackWithItsButton() {
        let remote = watching()
        remote.press(.right, to: "chat")
        expectLabel("Hide chat", of: "chat", remote)
        remote.press(.select, to: "chat")
        expectLabel("Chat", of: "chat", remote)
        remote.press(.select, to: "chat")
        expectLabel("Hide chat", of: "chat", remote)
    }

    func testBackToLiveIsNextToPauseAndHandsTheFocusToItWhenItGoes() {
        let remote = watching("behind")
        remote.press(.right, to: "back to live")
        remote.press(.right, to: "chat")
        remote.press(.right, to: "switch")
        remote.press(.left, to: "chat")
        remote.press(.left, to: "back to live")
        remote.press(.select, to: "play or pause")
        expectLabel("Pause", of: "play or pause", remote)
        XCTAssertFalse(remote.spot("back to live").exists)
    }

    func testAPauseTakesBackToLiveAwayAndLeavesTheFocusOnPlay() {
        let remote = watching("behind")
        remote.press(.right, to: "back to live")
        remote.press(.playPause, to: "play or pause")
        expectLabel("Play", of: "play or pause", remote)
        XCTAssertFalse(remote.spot("back to live").exists)
    }
}
