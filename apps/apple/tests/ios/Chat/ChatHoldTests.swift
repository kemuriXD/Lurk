import LurkShared
import Testing
import UIKit

@testable import LurkApple

/// Holding a line, and what can be done with it.
@MainActor
@Suite(.serialized)
struct ChatHoldTests {
    private typealias Sample = SampleChat

    private let feed = FakeChatFeed()
    private let chat: ChatModel

    init() { chat = ChatModel(feed: feed, clock: SampleFiles.clock()) }

    private func titles(_ row: Sample.Row) -> [String] { ChatHold.actions(ChatRowModel(row), chat).map(\.title) }

    @Test func aMessageCanBeCopiedAndItsWriterLookedUpOrHidden() {
        #expect(
            titles(Sample.row("1", Sample.wren, [Sample.text("let him cook")]))
                == ["Reply", "Copy message", "About wren", "Hide messages from wren"])
        #expect(titles(Sample.row("2", Sample.wren, deleted: true)) == ["About wren", "Hide messages from wren"])
        #expect(titles(Sample.row("3", nil, [Sample.text("Connected")], isLine: true)).isEmpty)
    }

    @Test func aNoticeCanBeDismissedOrTurnedOff() throws {
        let gift = Sample.row("1", nil, heading: "oddly_june gifted 5 subs", style: .TWITCH_SUB)
        #expect(titles(gift) == ["Dismiss", "Turn off subs and gifts", "All highlights"])
        let actions = ChatHold.actions(ChatRowModel(gift), chat)
        try #require(actions.count == 3)
        actions[0].act()
        #expect(feed.asked == ["dismiss 1"] && chat.note?.text == "Notice dismissed")
        actions[1].act()
        #expect(!feed.choices.settings.isOn(highlight: .SUBS_AND_GIFTS))
        actions[2].act()
        #expect(chat.panels.pages.count == 1)
    }

    @Test func aMentionIsStillSomebodysMessage() {
        let mention = Sample.row(
            "1", Sample.wren, [Sample.me("@you"), Sample.text(" look")], heading: "wren mentioned you", style: .MENTION)
        #expect(titles(mention).first == "Reply")
    }
}
