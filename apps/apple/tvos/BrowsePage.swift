import Observation

/// Browse, Live channels: the list, how far it is scrolled, and what had the focus last.
@MainActor
@Observable
final class BrowsePage: TVPage {
    let live: LiveModel
    private(set) var grid = RowScroll()
    @ObservationIgnored var didChange: () -> Void = {}
    private var last = TVSpot.loading

    init(live: LiveModel) {
        self.live = live
        live.didShow = { [weak self] in self?.listChanged() }
    }

    // MARK: - Focus

    var spot: TVSpot { has(last) ? last : home }

    /// The menu is only looked for where there is no card to the left.
    let isBesideMenu = true

    var isAtFirstRow: Bool { grid.isAtFirstRow || !spot.isCard }

    func has(_ spot: TVSpot) -> Bool {
        switch spot {
        case .liveChannels, .filter: true
        // Until the viewer has moved, the focus belongs to whichever card is the first.
        case let .card(id): home.isCard && (grid.isFresh ? id == grid.focusedID : grid.ids.contains(id))
        case .loading, .answer: home == spot
        default: false
        }
    }

    /// The header is reached from the first row only.
    func canFocus(_ spot: TVSpot, from focused: TVSpot?) -> Bool {
        spot.isCard || spot == .loading || grid.isAtFirstRow || focused?.isCard != true
    }

    func focusMoved(to spot: TVSpot, byViewer: Bool) {
        last = spot
        guard case let .card(id) = spot else { return }
        grid.focus(id, byViewer: byViewer)
        loadAhead()
    }

    func toFirstRow() {
        grid.leapToFirstRow()
        last = home
    }

    func startOver() {
        grid.startOver()
        last = home
    }

    /// Where the focus goes when it has no place of its own yet.
    private var home: TVSpot {
        switch live.snapshot.page {
        case .loading: .loading
        case .channels: grid.focusedID.map(TVSpot.card) ?? .loading
        default: .answer
        }
    }

    // MARK: - The list

    func follow() async {
        await live.follow()
    }

    func choose(_ filter: ChannelFilter) {
        if filter != live.snapshot.filter { grid.startOver() }
        live.choose(filter)
    }

    func answer(_ message: ListMessage) {
        grid.startOver()
        live.answer(message)
    }

    private func listChanged() {
        grid.update(live.snapshot.rows.map(\.id))
        didChange()
    }

    /// Asks for the next page in good time. One that failed is asked for again with the next press.
    private func loadAhead() {
        guard grid.isNearEnd else { return }
        let failed = live.snapshot.failedMore
        failed.forEach(live.retry)
        if failed.isEmpty { live.nearEnd() }
    }
}
