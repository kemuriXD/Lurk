import Foundation
import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// A stream opened from the lists of the TV app, and how each way out of it leads back to them.
@MainActor
struct TVStreamTests {
    private final class Clock { var time = ContinuousClock.now }

    private let clock = Clock()
    private let feed = FakeWatchFeed()
    private let watch: WatchModel
    private let chatFeed = FakeChatFeed()
    private let chat: TVChatModel
    private let model: TVModel
    private let streams = sampleStreams(20)
    private let ids: [String]

    init() {
        watch = WatchModel(feed: feed, player: LurkPlayer(engine: FakeEngine()))
        chat = TVChatModel(chat: ChatModel(feed: chatFeed))
        let clock = clock
        model = TVModel(FakeFeed(liveState(streams)), now: { clock.time })
        model.watches(with: watch, chat: chat)
        ids = streams.map { StreamRowModel($0).id }
    }

    /// Runs with the lists loaded and the focus on the card at `index`, whose stream is opened.
    private func watching(_ index: Int, _ body: () async throws -> Void) async throws {
        model.openingEnded()
        let lists = Task { await model.browse.live.follow() }
        let stream = Task { await watch.follow() }
        defer {
            lists.cancel()
            stream.cancel()
        }
        await settle(until: { model.wish.number > 0 && feed.isFollowed })
        model.focusMoved(to: model.wish.spot)
        model.focusMoved(to: .card(ids[index]))
        model.open(StreamRowModel(streams[index]))
        try await body()
    }

    private func play(_ view: Watch.WatchView = .PLAYING) async {
        feed.push(watchState(streams[1], view))
        await settle(until: { watch.snapshot?.stage == WatchStage(view) })
    }

    @Test func aCardOpensItsStreamAndLeavingLandsOnTheCard() async throws {
        try await watching(1) {
            #expect(feed.asked == ["open \(streams[1].displayName)"])
            #expect(model.isWatching)
            #expect(model.followed == nil)
            watch.close()
            #expect(!model.isWatching)
            #expect(model.wish.spot == .card(ids[1]))
        }
    }

    @Test func aStreamThatTheCoreClosedGivesTheListsBack() async throws {
        try await watching(1) {
            await play()
            feed.push(watchState(nil, .STARTING))
            await settle(until: { !model.isWatching })
            #expect(!model.isWatching)
            #expect(model.wish.spot == .card(ids[1]))
        }
    }

    @Test func anotherChannelLeavesTheListsAsTheyAre() async throws {
        try await watching(1) {
            feed.push(watchState(streams[1], switching: true, switchTo: [streams[7]]))
            await settle(until: { watch.snapshot?.others.isEmpty == false })
            watch.switchTo(ids[7])
            #expect(model.isWatching)
            watch.close()
            #expect(model.wish.spot == .card(ids[1]))
        }
    }

    /// How long the controls stay depends on it, and the core asks only at a press.
    @Test func turningVoiceOverOnOrOffCountsTheControlsTimeAnew() async throws {
        try await watching(1) {
            await play()
            let screen = try TVScreen(TVStream(watch: watch, chat: chat))
            defer { screen.close() }
            await settle(for: 0.3)
            let before = feed.asked.count
            for name in steppingNotices { NotificationCenter.default.post(name: name, object: nil) }
            #expect(feed.asked.dropFirst(before) == ["press", "press"])
        }
    }

    @Test func leavingTheAppAndComingBackTellsTheCore() async throws {
        try await watching(1) {
            await play()
            model.wentAway()
            model.cameBack()
            #expect(feed.asked.suffix(2) == ["app left", "app returned"])
            #expect(model.isWatching)
        }
    }

    /// Told in this order, or the stream from before would be loaded again first.
    @Test func afterHalfAnHourAwayTheListsAreBackAndNothingPlays() async throws {
        try await watching(6) {
            await play()
            model.wentAway()
            feed.push(watchState(streams[6], .PAUSED))
            clock.time += .seconds(31 * 60)
            model.cameBack()
            #expect(feed.asked.suffix(3) == ["app left", "close", "app returned"])
            #expect(!model.isWatching)
            #expect(model.wish.spot == .card(ids[0]))
        }
    }
}
