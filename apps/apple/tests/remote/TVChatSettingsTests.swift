import XCTest

/// The settings of chat with the remote: how they open, and that the focus goes into them and out again.
@MainActor
final class TVChatSettingsTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }

    /// A stream with its controls up and the focus on the button of chat.
    private func atChat() -> Remote {
        let remote = Remote("channels", on: card(0), stream: "plays")
        remote.press(.select, to: "play or pause")
        remote.press(.right, to: "chat")
        return remote
    }

    private func hold(_ remote: Remote) {
        XCUIRemote.shared.press(.select, forDuration: 1)
        remote.expect("chat position")
    }

    func testTheButtonOpensThemWhenItIsHeldAndHidesChatWhenItIsPressed() {
        let remote = atChat()
        hold(remote)
        remote.press(.menu, to: "chat")
        XCTAssertEqual(remote.spot("chat").label, "Hide chat")
        remote.press(.select)
        XCTAssert(remote.wait { remote.spot("chat").label == "Chat" }, remote.spot("chat").label)
        remote.press(.select)
        XCTAssert(remote.wait { remote.spot("chat").label == "Hide chat" }, remote.spot("chat").label)
    }

    func testThePlaceIsChosenInAList() {
        let remote = atChat()
        hold(remote)
        remote.press(.select, to: "place RIGHT")
        remote.press(.down, to: "place LEFT")
        remote.press(.select)
        XCTAssert(remote.wait { remote.spot("place LEFT").isSelected })
        remote.press(.menu, to: "chat position")
        remote.press(.down, to: "chat messages")
        remote.press(.down, to: "chat width")
        remote.press(.down, to: "chat background")
        remote.press(.menu, to: "chat")
    }

    /// The list is longer than the page.
    func testEveryHighlightCanBeReached() {
        let remote = atChat()
        hold(remote)
        for _ in 0..<6 { remote.press(.down) }
        remote.expect("chat highlights")
        remote.press(.select, to: "highlight YOUR_NAME")
        for _ in 0..<14 { remote.press(.down) }
        remote.expect("highlight MOD_ANNIVERSARIES")
        remote.expectDrawn("highlight MOD_ANNIVERSARIES")
        remote.press(.menu, to: "chat highlights")
    }

    func testTheArrowsMoveTheBoxAndThenChangeItsSize() {
        let remote = atChat()
        hold(remote)
        remote.press(.select, to: "place RIGHT")
        for _ in 0..<7 { remote.press(.down) }
        remote.expect("chat byHand")
        remote.press(.select, to: "placing chat")
        remote.press(.left)
        XCTAssert(remote.wait { remote.spot("placing chat").label.hasPrefix("Move chat") })
        remote.press(.select)
        XCTAssert(remote.wait { remote.spot("placing chat").label.hasPrefix("10 messages") })
        remote.press(.down)
        XCTAssert(remote.wait { remote.spot("placing chat").label.hasPrefix("9 messages") })
        remote.press(.menu)
        remote.press(.menu, to: "chat byHand")
    }
}
