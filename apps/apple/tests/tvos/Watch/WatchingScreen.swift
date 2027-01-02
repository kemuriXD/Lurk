import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

extension TVScreen {
    /// What chat is like while a stream is watched.
    struct Chat {
        var said: Lurk.feature.chat.ChatUiState
        var choices = SampleChoices()
        /// What the viewer does with the remote before the picture is taken.
        var doing: (WatchRemote) -> Void = { _ in }
    }

    /// A stream with `state` over `video`. There is no chat unless it is given. The focus is on `spot` where it
    /// isn't where it starts.
    init(
        watching stream: Lurk.core.model.Stream, _ state: Watch.WatchUiState, on spot: WatchSpot? = nil,
        over video: CALayer, look: GlassLook? = nil, pictures: Pictures,
        chat given: Chat? = nil
    ) async throws {
        let feed = FakeWatchFeed()
        let player = LurkPlayer(engine: FakeEngine())
        player.screen.put(video, behind: nil)
        let watch = WatchModel(feed: feed, player: player)
        watch.open(stream)
        feed.push(watchState(stream))
        let following = Task { await watch.follow() }
        defer { following.cancel() }
        // A stream has played before it pauses, breaks or ends.
        await settle(until: { watch.hasPlayed })
        feed.push(state)
        await settle(until: { watch.snapshot?.stage == WatchStage(state.view) })
        await settle(for: 0.1)

        let chatFeed = FakeChatFeed(given?.said, choices: given?.choices ?? SampleChoices())
        let chat = TVChatModel(chat: ChatModel(feed: chatFeed, clock: SampleFiles.clock()))
        chat.isOn = given != nil

        let snapshot = try #require(watch.snapshot)
        let remote = WatchRemote(watch: watch, chat: chat, snapshot: snapshot)
        if let spot {
            remote.reached(remote.spot)
            remote.reached(spot)
        }
        try self.init(
            TVWatch(watch: watch, chat: chat, snapshot: snapshot, remote: remote).disabled(true)
                .environment(\.holdsStill, true)
                .environment(\.glassLook, look)
                .environment(\.pictures, pictures)
        )
        if let given {
            await need("chat is drawn") { [window] in window.hasDrawn(given.said) }
            given.doing(remote)
        }
        await settle(for: 0.8)
    }
}
