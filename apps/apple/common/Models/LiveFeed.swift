import LurkShared

/// The core's Browse list, as the model needs it.
@MainActor
protocol LiveFeed {
    var current: Lurk.feature.browse.TopLiveUiState { get }
    /// Hands over every state, until the task that asks is cancelled.
    func follow(_ receive: (Lurk.feature.browse.TopLiveUiState) -> Void) async
    func send(_ intent: any Lurk.feature.browse.TopLiveIntent)
}

/// The real one. The core loads and refreshes only while it is followed.
struct CoreLiveFeed: LiveFeed {
    let list: Lurk.feature.browse.TopLiveViewModel

    var current: Lurk.feature.browse.TopLiveUiState { list.state.value }

    func follow(_ receive: (Lurk.feature.browse.TopLiveUiState) -> Void) async {
        do {
            for try await state in list.state.asAsyncSequence() { receive(state) }
        } catch {
            // The list ends only when the core is closed.
        }
    }

    func send(_ intent: any Lurk.feature.browse.TopLiveIntent) {
        list.onIntent(intent: intent)
    }
}
