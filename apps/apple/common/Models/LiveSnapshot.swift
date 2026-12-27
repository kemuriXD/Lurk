import LurkShared

/// What a whole page of live channels shows.
enum LiveListPage: Equatable, Sendable {
    case loading
    case offline
    /// There are channels. `notResponding` is a service whose half of the list failed.
    case channels(notResponding: Service?)
    case quiet(on: Service?, instead: Service?)
    /// Nothing to show because a service failed. nil: every service shown did.
    case notResponding(Service?)

    init(_ page: Lurk.feature.browse.LivePage) {
        switch page.sealedType() {
        case .loading: self = .loading
        case .offline: self = .offline
        case let .channels(found):
            self = .channels(notResponding: found.value.notResponding.map(Service.init))
        case let .quiet(found):
            self = .quiet(on: found.value.on.map(Service.init), instead: found.value.instead.map(Service.init))
        case let .notResponding(found):
            self = .notResponding(found.value.platform.map(Service.init))
        }
    }
}

extension LiveListPage {
    var canBeFiltered: Bool { self != .offline && self != .notResponding(nil) }
}

/// One state of the Browse list in Swift's own values.
struct LiveSnapshot {
    var filter = ChannelFilter.all
    var page = LiveListPage.loading
    var rows: [StreamRowModel] = []
    var canLoadMore = false
    var loadingMore = false
    var refreshing = false
    /// The services whose next page failed. Each waits to be asked again.
    var failedMore: [Service] = []

    init() {}

    init(_ state: Lurk.feature.browse.TopLiveUiState) {
        filter = ChannelFilter(state.filter)
        page = LiveListPage(state.page)
        rows = state.streams.map(StreamRowModel.init)
        canLoadMore = state.canLoadMore
        loadingMore = state.loadingMore
        refreshing = state.refreshing
        // Not `loadMoreErrors`: reading a map with an enum in it from Swift ends the app.
        failedMore = Self.failedMore(state.platforms)
    }

    static func failedMore(_ platforms: [Lurk.feature.browse.TopLivePlatform]) -> [Service] {
        platforms.filter { $0.loadMoreError != nil }.map { Service($0.platform) }
    }
}
