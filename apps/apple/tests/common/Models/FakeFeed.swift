import LurkShared
import Testing

@testable import LurkApple

typealias Browse = Lurk.feature.browse

/// The Browse list as a test hands it out, and what was asked of it.
@MainActor
final class FakeFeed: LiveFeed {
    private(set) var current: Browse.TopLiveUiState
    private(set) var asked: [String] = []
    private var follower: AsyncStream<Browse.TopLiveUiState>.Continuation?

    var isFollowed: Bool { follower != nil }

    init(_ state: Browse.TopLiveUiState = liveState()) {
        current = state
    }

    func push(_ state: Browse.TopLiveUiState) {
        current = state
        follower?.yield(state)
    }

    func follow(_ receive: (Browse.TopLiveUiState) -> Void) async {
        let (states, continuation) = AsyncStream.makeStream(of: Browse.TopLiveUiState.self)
        follower = continuation
        defer { follower = nil }
        receive(current)
        for await state in states { receive(state) }
    }

    func send(_ intent: any Browse.TopLiveIntent) {
        switch intent.sealedType() {
        case .loadMore: asked.append("more")
        case .refresh: asked.append("refresh")
        case let .retry(retry): asked.append("retry \(retry.value.platform)")
        case let .selectFilter(select): asked.append("filter \(select.value.filter)")
        }
    }
}

/// A list with nothing wrong, unless a test says otherwise.
func liveState(
    _ streams: [Lurk.core.model.Stream] = [], filter: Lurk.feature.common.PlatformFilter = .ALL,
    page: Browse.LivePage = Browse.LivePage.Channels(notResponding: nil), canLoadMore: Bool = false,
    loadingMore: Bool = false, refreshing: Bool = false
) -> Browse.TopLiveUiState {
    Browse.TopLiveUiState(
        filter: filter, streams: streams, slices: [:], canLoadMore: canLoadMore, loadingMore: loadingMore,
        loadMoreErrors: [:], retrying: [], refreshing: refreshing, page: page
    )
}

/// Channels that no one has, biggest first.
func sampleStreams(_ count: Int) -> [Lurk.core.model.Stream] {
    (0..<count).map { index in
        sampleStream("Channel\(index)", kick: index % 3 == 0, viewers: Int64(9000 - index * 10))
    }
}

/// Lets the main thread work until `done`, or for two seconds.
@MainActor
func settle(until done: () -> Bool = { false }, for seconds: Double = 2) async {
    let end = ContinuousClock.now + .seconds(seconds)
    while !done(), ContinuousClock.now < end { try? await Task.sleep(for: .milliseconds(10)) }
}

/// The same for what a picture can't be taken without. A slow machine gets its time, and a page that never gets there
/// says so, where its picture would only be another one.
@MainActor
func need(
    _ what: String, for seconds: Double = 60, _ location: SourceLocation = #_sourceLocation, _ done: () -> Bool
) async {
    await settle(until: done, for: seconds)
    #expect(done(), "\(what): not after \(seconds) s", sourceLocation: location)
}
