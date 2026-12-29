import LurkShared

/// The core's watching screen, as the model needs it.
@MainActor
protocol WatchFeed {
    var current: Lurk.feature.player.WatchUiState { get }
    /// Hands over every state, until the task that asks is cancelled.
    func follow(_ receive: (Lurk.feature.player.WatchUiState) -> Void) async
    func send(_ intent: Lurk.feature.player.WatchIntent)
}

/// The real one, and the one place that starts, pauses and stops a stream. The core asks for a channel's latest details
/// only while it is followed.
struct CoreWatchFeed: WatchFeed {
    let watch: Lurk.feature.player.WatchViewModel

    var current: Lurk.feature.player.WatchUiState { watch.state.value }

    func follow(_ receive: (Lurk.feature.player.WatchUiState) -> Void) async {
        do {
            for try await state in watch.state.asAsyncSequence() { receive(state) }
        } catch {
            // It ends only when the core is closed.
        }
    }

    func send(_ intent: Lurk.feature.player.WatchIntent) {
        watch.onIntent(intent: intent)
    }
}
