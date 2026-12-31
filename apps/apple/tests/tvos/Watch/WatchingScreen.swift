import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

extension TVScreen {
    /// A stream with `state` over `video`, and the focus on `spot` where it isn't where it starts.
    init(
        watching stream: Lurk.core.model.Stream, _ state: Watch.WatchUiState, on spot: WatchSpot? = nil,
        over video: CALayer, look: GlassLook? = nil, pictures: Pictures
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

        let snapshot = try #require(watch.snapshot)
        let remote = WatchRemote(watch: watch, snapshot: snapshot)
        if let spot {
            remote.reached(remote.spot)
            remote.reached(spot)
        }
        try self.init(
            TVWatch(watch: watch, snapshot: snapshot, remote: remote).disabled(true)
                .environment(\.holdsStill, true)
                .environment(\.glassLook, look)
                .environment(\.pictures, pictures)
        )
        await settle(for: 0.8)
    }
}
