import CoreGraphics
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

    var down: CGFloat { grid.down }

    var isBesideMenu: Bool { !spot.isCard || grid.column == 0 }

    var above: Above? {
        guard spot.isCard else { return spot == .answer || spot == .loading ? .menu : nil }
        if let above = grid.above { return .spot(.card(above)) }
        return grid.column == 0 && failed == nil ? .menu : nil
    }

    func has(_ spot: TVSpot) -> Bool {
        switch spot {
        case .liveChannels: true
        case .filter: live.snapshot.page.canBeFiltered
        case .tryAgain: failed != nil
        // Until the viewer has moved, the focus belongs to whichever card is the first.
        case let .card(id): home.isCard && (grid.isFresh ? id == grid.focusedID : grid.ids.contains(id))
        case .loading, .answer: home == spot
        default: false
        }
    }

    /// What is above the cards is reached from the first row only: from each column what is over it, or the message if
    /// there is one.
    func canFocus(_ spot: TVSpot, from focused: TVSpot?) -> Bool {
        if spot.isCard || spot == .loading || spot == .answer { return true }
        guard focused?.isCard == true else { return true }
        guard grid.isAtFirstRow else { return false }
        if failed != nil { return spot == .tryAgain }
        return switch grid.column {
        case 0: spot == .menuButton
        case 1: spot == .liveChannels
        default: spot == .filter
        }
    }

    func focusMoved(to spot: TVSpot, byViewer: Bool) {
        last = spot
        guard case let .card(id) = spot else { return }
        grid.focus(id, byViewer: byViewer)
        loadAhead()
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

    /// The service whose part of the list is missing, or whose next page is.
    var failed: Service? {
        guard case let .channels(notResponding) = live.snapshot.page else { return nil }
        return notResponding ?? live.snapshot.failedMore.first
    }

    /// Asks only the service that failed.
    func tryAgain() {
        if let failed { live.retry(failed) }
    }

    private func listChanged() {
        grid.update(live.snapshot.rows.map(\.id))
        // The message has gone from under the focus.
        if last == .tryAgain, failed == nil, let first = grid.ids.first {
            grid.focus(first, byViewer: false)
            last = home
        }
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
