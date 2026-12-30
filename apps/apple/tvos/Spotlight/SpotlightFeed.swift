import LurkShared

/// The core's Spotlight, as the page needs it.
@MainActor
protocol SpotlightFeed {
    /// Hands over every state, until the task that asks is cancelled.
    func follow(_ receive: (Lurk.feature.browse.SpotlightUiState) -> Void) async
    /// The focus is in this row, on this channel. nil: on none, and no other becomes the big one.
    func focus(row: String, channel: String?)
    func refresh()
    /// Asks one service again for what it failed to answer.
    func retry(_ service: Service)
}

/// The real one. The core loads and refreshes only while it is followed.
struct CoreSpotlightFeed: SpotlightFeed {
    let spotlight: Lurk.feature.browse.SpotlightViewModel

    func follow(_ receive: (Lurk.feature.browse.SpotlightUiState) -> Void) async {
        do {
            for try await state in spotlight.state.asAsyncSequence() { receive(state) }
        } catch {
            // Spotlight ends only when the core is closed.
        }
    }

    func focus(row: String, channel: String?) {
        spotlight.onIntent(intent: Lurk.feature.browse.SpotlightIntent.Focus(row: row, stream: channel))
    }

    func refresh() {
        spotlight.onIntent(intent: Lurk.feature.browse.SpotlightIntent.Refresh.shared)
    }

    func retry(_ service: Service) {
        spotlight.onIntent(intent: Lurk.feature.browse.SpotlightIntent.Retry(platform: service.platform))
    }
}
