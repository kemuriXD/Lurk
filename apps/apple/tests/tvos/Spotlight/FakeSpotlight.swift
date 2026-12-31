import LurkShared

@testable import LurkApple

typealias Spotlight = Lurk.feature.browse.SpotlightUiState

/// Spotlight as a test hands it out, and what was asked of it.
@MainActor
final class FakeSpotlight: SpotlightFeed {
    private(set) var asked: [String] = []
    private var state: Spotlight
    private var follower: AsyncStream<Spotlight>.Continuation?

    init(_ state: Spotlight) {
        self.state = state
    }

    func push(_ state: Spotlight) {
        self.state = state
        follower?.yield(state)
    }

    func follow(_ receive: (Spotlight) -> Void) async {
        let (states, continuation) = AsyncStream.makeStream(of: Spotlight.self)
        follower = continuation
        defer { follower = nil }
        receive(state)
        for await state in states { receive(state) }
    }

    func focus(row: String, channel: String?) {
        asked.append("\(row) \(channel ?? "-")")
    }

    func refresh() {
        asked.append("refresh")
    }

    func retry(_ service: Service) {
        asked.append("retry \(service.name)")
    }

    func forget() {
        asked = []
    }
}

/// A row of Spotlight. Without channels it is still on its way.
func spotlightRow(_ category: String?, _ streams: [Lurk.core.model.Stream]) -> Lurk.feature.browse.SpotlightRow {
    Lurk.feature.browse.SpotlightRow(
        id: category.map { "category:\($0.lowercased())" } ?? "live", category: category, streams: streams,
        loading: streams.isEmpty
    )
}

/// Spotlight with nothing wrong, on its first channel, unless a test says otherwise.
func spotlightState(
    _ rows: [Lurk.feature.browse.SpotlightRow], picked: Lurk.core.model.Stream? = nil,
    page: Browse.LivePage = Browse.LivePage.Channels(notResponding: nil)
) -> Spotlight {
    Spotlight(picked: picked ?? rows.lazy.flatMap(\.streams).first, rows: rows, page: page)
}
