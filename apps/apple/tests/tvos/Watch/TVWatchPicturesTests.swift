import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Each signed-off frame of watching on the TV, and the states between them, with channels that no one has.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on tvOS 27.2 only"), .serialized)
struct TVWatchPictures {
    private let stream = channel(
        "Mossback", "Night Drive", 4200, 0, title: "🎄 WINTER GIVEAWAY STREAM! 🎄 !tactics !giveaway",
        startedAt: RunningTime.stillAt.addingTimeInterval(-13572)
    )
    private let others = Array(channels.dropFirst(3).prefix(4))

    @Test func playing() async throws {
        try await picture(watchState(stream), "W1-playing")
    }

    @Test func controlsHidden() async throws {
        try await picture(watchState(stream, controls: false), "W2-hidden")
    }

    @Test func paused() async throws {
        try await picture(paused, "W3-paused")
    }

    @Test func starting() async throws {
        try await picture(watchState(stream, .STARTING), "W4-starting")
    }

    @Test func reconnecting() async throws {
        try await picture(watchState(stream, .RECONNECTING), "W5-reconnecting")
    }

    @Test func wontPlay() async throws {
        try await picture(watchState(stream, .WONT_PLAY, switchTo: others), "W6-wont-play")
    }

    @Test func streamOver() async throws {
        try await picture(watchState(stream, .ENDED, switchTo: others), "W7-ended")
    }

    @Test func switching() async throws {
        try await picture(watchState(stream, switching: true, switchTo: others), "W16-switching")
    }

    @Test func theSwitchButtonHasTheFocus() async throws {
        try await picture(watchState(stream), "switch-focused", on: .switchStream)
    }

    @Test func backToLiveHasTheFocus() async throws {
        try await picture(paused, "back-to-live-focused", on: .backToLive)
    }

    @Test func aTileUnderAStreamThatWontPlay() async throws {
        let tile = WatchSpot.tile(OtherChannel(others[0]).id)
        try await picture(watchState(stream, .WONT_PLAY, switchTo: others), "wont-play-tile", on: tile)
    }

    @Test func itWaitsForMore() async throws {
        try await picture(watchState(stream, buffering: true, controls: false), "buffering")
    }

    @Test func theOthersAreStillComing() async throws {
        try await picture(watchState(stream, switching: true), "switching-loading")
    }

    @Test func overWithNoOneElse() async throws {
        try await picture(watchState(stream, .ENDED), "ended-alone")
    }

    @Test func longNames() async throws {
        let long = "Extraordinarily_Long_Name_That_Goes_On_And_On"
        let title = "A title that says all there is to say about this stream and then a little more 🔥"
        let others = [
            sampleStream(long, category: long), sampleStream("ゲーム実況チャンネル", category: nil),
            sampleStream("אורות_הנמל", category: "ארץ החולות"),
        ]
        let loud = channel(
            long, kick: true, "", 1_500_000, 0, title: title, startedAt: RunningTime.stillAt.addingTimeInterval(-13572)
        )
        try await picture(watchState(loud, switching: true, switchTo: others), "watching-long-names", of: loud)
    }

    @Test func aChannelWithNothingButItsName() async throws {
        let bare = sampleStream("Mossback", title: "", category: nil)
        try await picture(watchState(bare), "bare", of: bare)
    }

    // MARK: - Drawing

    private var paused: Watch.WatchUiState { watchState(stream, .PAUSED, live: false, backToLive: true) }

    /// The page with `state`, and the focus on `spot` where it isn't where it starts.
    private func picture(
        _ state: Watch.WatchUiState, _ name: String, of stream: Lurk.core.model.Stream? = nil,
        on spot: WatchSpot? = nil, testName: String = #function
    ) async throws {
        let stream = stream ?? self.stream
        let feed = FakeWatchFeed()
        let player = LurkPlayer(engine: FakeEngine())
        player.screen.put(video(), behind: nil)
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

        let snapshot = try #require(watch.snapshot)
        let remote = WatchRemote(watch: watch, snapshot: snapshot)
        if let spot {
            remote.reached(remote.spot)
            remote.reached(spot)
        }
        let screen = try TVScreen(
            TVWatch(watch: watch, snapshot: snapshot, remote: remote).disabled(true)
                .environment(\.holdsStill, true)
                .environment(\.pictures, await pictures(of: channels + [self.stream]))
        )
        defer { screen.close() }
        await settle(for: 0.8)
        screen.compare(name, testName: testName)
    }

    /// In place of a video: a light part over a dark one to show the shades. Plain, for small files.
    private func video() -> CALayer {
        let layer = CAGradientLayer()
        let light = UIColor(red: 0.62, green: 0.72, blue: 0.63, alpha: 1).cgColor
        let dark = UIColor(red: 0.25, green: 0.42, blue: 0.31, alpha: 1).cgColor
        layer.colors = [light, light, dark, dark]
        layer.locations = [0, 0.4, 0.4, 1]
        return layer
    }
}
