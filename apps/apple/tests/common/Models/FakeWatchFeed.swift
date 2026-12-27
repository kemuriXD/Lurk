import LurkShared

@testable import LurkApple

typealias Watch = Lurk.feature.player

/// The watching screen's core as a test hands it out, and what was asked of it.
@MainActor
final class FakeWatchFeed: WatchFeed {
    private(set) var current: Watch.WatchUiState
    private(set) var asked: [String] = []
    private var follower: AsyncStream<Watch.WatchUiState>.Continuation?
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
        defer { follower = nil }
        receive(current)
        for await state in states { receive(state) }
    }

    func send(_ intent: Watch.WatchIntent) {
        let name =
            switch intent {
            case let open as Watch.WatchIntent.Open: "open \(open.stream.displayName)"
            case is Watch.WatchIntent.Close: "close"
            case is Watch.WatchIntent.Tap: "tap"
            case is Watch.WatchIntent.PlayPause: "play or pause"
            case is Watch.WatchIntent.BackToLive: "back to live"
            case is Watch.WatchIntent.Reload: "reload"
            case is Watch.WatchIntent.TryAgain: "try again"
            case is Watch.WatchIntent.AppLeft: "app left"
            case is Watch.WatchIntent.AppReturned: "app returned"
            default: "something else"
            }
        asked.append(name)
        onSend(name)
    }
}

/// A stream that plays at live with its controls up, unless a test says otherwise.
func watchState(
    _ stream: Lurk.core.model.Stream?, _ view: Watch.WatchView = .PLAYING, buffering: Bool = false,
    controls: Bool = true, live: Bool = true, backToLive: Bool = false
) -> Watch.WatchUiState {
    Watch.WatchUiState(
        stream: stream, view: view, buffering: buffering, controls: controls, live: live, backToLive: backToLive,
        switching: false, switchTo: []
    )
}
