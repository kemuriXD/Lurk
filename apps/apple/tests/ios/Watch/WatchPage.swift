import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

extension PhoneModel {
    /// The phone with a chat that the core says nothing of, and that is hidden sideways.
    convenience init(
        live: LiveModel, watch: WatchModel, flight: PreviewFlight? = nil,
        now: @escaping () -> ContinuousClock.Instant = { .now }
    ) {
        self.init(
            live: live, watch: watch, chat: ChatModel(feed: FakeChatFeed(choices: SampleChoices(sideways: .HIDDEN))),
            flight: flight,
            now: now)
    }

    /// The phone with nothing to watch.
    convenience init(live: LiveModel, now: @escaping () -> ContinuousClock.Instant = { .now }) {
        let watch = WatchModel(feed: FakeWatchFeed(), player: LurkPlayer(engine: FakeEngine()))
        self.init(live: live, watch: watch, now: now)
    }
}

/// The phone app with a stream opened from its list.
@MainActor
struct WatchPage {
    static let upright = CGSize(width: 402, height: 874)
    static let sideways = CGSize(width: 874, height: 402)

    let feed: FakeWatchFeed
    let player: LurkPlayer
    let phone: PhoneModel
    let screen: Screen

    init(
        _ stream: Lurk.core.model.Stream = sampleStream(), feed: FakeWatchFeed? = nil, player: LurkPlayer? = nil,
        size: CGSize = upright, still: Bool = true, look: GlassLook? = nil, flight: PreviewFlight? = nil
    ) async throws {
        self.feed = feed ?? FakeWatchFeed()
        self.player = player ?? LurkPlayer(engine: FakeEngine())
        let watch = WatchModel(feed: self.feed, player: self.player)
        phone = PhoneModel(
            live: LiveModel(feed: FakeFeed(liveState(sampleStreams(30)))), watch: watch,
            flight: flight ?? PreviewFlight(atOnce: still)
        )
        phone.openingEnded()
        let isUpright = size.height > size.width
        screen = try Screen(
            PhoneRoot(model: phone).environment(\.holdsStill, still).environment(\.glassLook, look), size: size,
            top: isUpright ? 62 : 0, bottom: isUpright ? 34 : 20, sides: isUpright ? 0 : 62
        )
        // Nobody taps a list that isn't there yet.
        await settle(until: { [self] in phone.live.snapshot.rows.count == 30 })
        phone.live.onWatch(stream)
        await settle(until: { [self] in self.feed.isFollowed })
    }

    func show(_ state: Watch.WatchUiState) async {
        feed.push(state)
        await settle(until: {
            phone.watch.snapshot?.stage == WatchStage(state.view)
                && phone.watch.snapshot?.hasControlsUp == state.controls
        })
        await screen.rest()
    }

    func turn(_ size: CGSize) async {
        screen.window.frame = CGRect(origin: .zero, size: size)
        screen.window.layoutIfNeeded()
        await screen.rest()
    }

    func labels() -> [String] { screen.controls().map(\.label) }

    func close() { screen.close() }
}
