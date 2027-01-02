import LurkShared
import UIKit

@testable import LurkApple

typealias Watch = Lurk.feature.player

/// The watching screen's core as a test hands it out, and what was asked of it.
@MainActor
final class FakeWatchFeed: WatchFeed {
    private(set) var current: Watch.WatchUiState
    private(set) var asked: [String] = []
    private var follower: AsyncStream<Watch.WatchUiState>.Continuation?
    /// One that is cancelled can end after the next has begun.
    private var followers = 0
    /// What the core does with an order, where a test needs it done.
    var onSend: (String) -> Void = { _ in }

    var isFollowed: Bool { follower != nil }

    init(_ state: Watch.WatchUiState = watchState(nil)) {
        current = state
    }

    func push(_ state: Watch.WatchUiState) {
        current = state
        follower?.yield(state)
    }

    func follow(_ receive: (Watch.WatchUiState) -> Void) async {
        let (states, continuation) = AsyncStream.makeStream(of: Watch.WatchUiState.self)
        follower = continuation
        followers += 1
        let own = followers
        defer { if own == followers { follower = nil } }
        receive(current)
        for await state in states { receive(state) }
    }

    func send(_ intent: Watch.WatchIntent) {
        let name = channelIntent(intent) ?? plainIntent(intent)
        asked.append(name)
        onSend(name)
    }

    private func channelIntent(_ intent: Watch.WatchIntent) -> String? {
        switch intent {
        case let open as Watch.WatchIntent.Open: "open \(open.stream.displayName)"
        case let other as Watch.WatchIntent.SwitchTo: "switch to \(other.stream.displayName)"
        case let list as Watch.WatchIntent.ShowSwitch: list.on ? "show the others" : "hide the others"
        case is Watch.WatchIntent.Close: "close"
        default: nil
        }
    }

    private func plainIntent(_ intent: Watch.WatchIntent) -> String {
        switch intent {
        case is Watch.WatchIntent.Press: "press"
        case is Watch.WatchIntent.Tap: "tap"
        case is Watch.WatchIntent.PlayPause: "play or pause"
        case is Watch.WatchIntent.BackToLive: "back to live"
        case is Watch.WatchIntent.Reload: "reload"
        case is Watch.WatchIntent.TryAgain: "try again"
        case is Watch.WatchIntent.AppLeft: "app left"
        case is Watch.WatchIntent.AppReturned: "app returned"
        default: "something else"
        }
    }
}

/// A stream that plays at live with its controls up, unless a test says otherwise.
func watchState(
    _ stream: Lurk.core.model.Stream?, _ view: Watch.WatchView = .PLAYING, buffering: Bool = false,
    controls: Bool = true, live: Bool = true, backToLive: Bool = false, switching: Bool = false,
    switchTo: [Lurk.core.model.Stream] = []
) -> Watch.WatchUiState {
    Watch.WatchUiState(
        stream: stream, view: view, buffering: buffering, controls: controls, live: live, backToLive: backToLive,
        switching: switching, switchTo: switchTo
    )
}

/// What the system says when VoiceOver or Switch Control is turned on or off.
let steppingNotices = [
    UIAccessibility.voiceOverStatusDidChangeNotification, UIAccessibility.switchControlStatusDidChangeNotification,
]
