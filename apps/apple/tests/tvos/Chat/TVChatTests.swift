import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// When the box is there, and what the button for it does.
@MainActor
@Suite(.serialized)
struct TVChatTests {
    private typealias Sample = SampleChat

    private let feed = FakeWatchFeed()
    private let chatFeed = FakeChatFeed()
    private let watch: WatchModel
    private let chat: TVChatModel
    private let stream = sampleStream()

    init() {
        watch = WatchModel(feed: feed, player: LurkPlayer(engine: FakeEngine()))
        chat = TVChatModel(chat: ChatModel(feed: chatFeed))
    }

    private func watching(_ body: (TVScreen) async throws -> Void) async throws {
        watch.open(stream)
        let screen = try TVScreen(TVStream(watch: watch, chat: chat))
        defer { screen.close() }
        await settle(until: { feed.isFollowed })
        try await body(screen)
    }

    @Test func theCoreIsConnectedOnlyWhileTheBoxIsThere() async throws {
        try await watching { screen in
            await settle(until: { chatFeed.isFollowed })
            #expect(chatFeed.isFollowed)
            await settle(until: { screen.window.chatList != nil })
            #expect(screen.window.chatList != nil)

            let remote = WatchRemote(watch: watch, chat: chat, snapshot: try #require(watch.snapshot))
            remote.press(.chat)
            await settle(until: { !chatFeed.isFollowed && screen.window.chatList == nil })
            #expect(!chatFeed.isFollowed && screen.window.chatList == nil)
            remote.press(.chat)
            await settle(until: { chatFeed.isFollowed && screen.window.chatList != nil })
            #expect(chatFeed.isFollowed && screen.window.chatList != nil)

            watch.wentAway()
            await settle(until: { !chatFeed.isFollowed })
            #expect(!chatFeed.isFollowed)
        }
    }

    @Test func aMessageOfTheStreamHasTheScreenForItself() async throws {
        try await watching { screen in
            feed.push(watchState(stream, .PAUSED, live: false))
            await settle(until: { watch.snapshot?.stage == .paused && screen.window.chatList != nil })
            #expect(screen.window.chatList != nil)
            feed.push(watchState(stream, .ENDED))
            await settle(until: { screen.window.chatList == nil })
            #expect(screen.window.chatList == nil)
        }
    }

    @Test func theNewestMessageIsAtTheBottom() async throws {
        try await watching { screen in
            await settle(until: { chatFeed.isFollowed })
            let rows = (0..<60).map { Sample.row("m\($0)", Sample.tofu, [Sample.text("message \($0)")]) }
            let state = Sample.state(rows)
            chatFeed.push(state)
            await settle(until: { screen.window.hasDrawn(state) })
            let list = try #require(screen.window.chatList).list
            #expect(abs(list.contentOffset.y + list.bounds.height - list.contentSize.height) < 1)
            #expect(list.contentSize.height > list.bounds.height)
        }
    }
}
