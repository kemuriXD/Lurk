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

/// Each signed-off frame of the box in its starting place, with messages that nobody wrote.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on tvOS 27.2 only"), .serialized)
struct TVChatPictures {
    private typealias Sample = SampleChat

    private let stream = channel(
        "Mossback", "Night Drive", 4200, 0, title: "WINTER GIVEAWAY STREAM",
        startedAt: RunningTime.stillAt.addingTimeInterval(-13572)
    )
    private static let end = RunningTime.stillAt.timeIntervalSince1970
    private static let question = "first time here, is this the last round of the cup?"
    private static let usual: [Sample.Row] = [
        Sample.row("1", Sample.pinto, [Sample.text(question)]),
        Sample.row("2", Sample.softserve, [Sample.text("yes, winner takes it "), Sample.emote("moon-5")]),
        Sample.row("3", Sample.dashh, [Sample.emote("ball-9"), Sample.text(" "), Sample.emote("ball-9")]),
        Sample.row("4", Sample.maple, [Sample.text("top corner "), Sample.emote("crown-5", width: 75)]),
        Sample.row("5", Sample.june, [Sample.emote("moon-5")]),
        Sample.row("6", Sample.tofu, [Sample.text("still in it "), Sample.emote("gem")]),
        Sample.row("7", Sample.bram, [Sample.emote("ball-9")]),
        Sample.row("8", Sample.wren, [Sample.text("let him cook")]),
    ]

    @Test func messages() async throws {
        try await picture(Sample.state(Self.usual), "W17-open")
        try await picture(Sample.state(Self.usual), "W8-controls", controls: true, on: .chat)
    }

    @Test func cards() async throws {
        let rows = [
            Sample.row("b", nil, heading: "oddly_june gifted 5 subs", style: .TWITCH_SUB),
            Sample.row(
                "c", Sample.tofu, [Sample.text("for the next save")], heading: "tofu cheered 500 bits",
                style: .TWITCH_CHEER),
            Sample.row("e", Sample.softserve, [Sample.text("yes")], reply: ("pinto", Self.question)),
            Sample.row(
                "a", Sample.wren, [Sample.me("@you"), Sample.text(" did you see that one?")],
                heading: "wren mentioned you", style: .MENTION),
        ]
        try await picture(Sample.state(Self.usual + rows), "W20-cards")
    }

    @Test func notices() async throws {
        let poll = Sample.poll(
            "Where does the next one go?", [("Left", 58), ("Right", 31), ("Down the middle", 11)],
            endsAt: Self.end + 72)
        try await picture(Sample.state(Self.usual, notices: [poll]), "W26-poll")
        try await picture(Sample.state(Self.usual, notices: [Sample.pin(Self.usual[0])]), "W25-pin")
    }

    @Test func states() async throws {
        try await picture(Sample.state([], .JOINING), "W30-joining")
        try await picture(Sample.state(Self.usual, .RECONNECTING), "W31-reconnecting")
        try await picture(Sample.state([]), "W32-quiet")
        try await picture(Sample.state(Self.usual, sevenTvFails: true), "W33-7tv")
    }

    @Test func lessTransparency() async throws {
        try await picture(Sample.state(Self.usual), "W87-solid", look: .solid)
    }

    private func picture(
        _ said: Lurk.feature.chat.ChatUiState, _ name: String, controls: Bool = false, on spot: WatchSpot? = nil,
        look: GlassLook? = nil, testName: String = #function
    ) async throws {
        let video = CAGradientLayer()
        video.colors = [
            UIColor(red: 0.62, green: 0.72, blue: 0.63, alpha: 1).cgColor,
            UIColor(red: 0.25, green: 0.42, blue: 0.31, alpha: 1).cgColor,
        ]
        let screen = try await TVScreen(
            watching: stream, watchState(stream, controls: controls), on: spot, over: video, look: look,
            pictures: await pictures(of: [stream]), chat: said)
        defer { screen.close() }
        screen.compare(name, testName: testName)
    }
}
