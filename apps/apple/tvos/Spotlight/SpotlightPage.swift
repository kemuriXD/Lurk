import CoreGraphics
import Observation

/// Spotlight: one big channel over rows of live channels. The core decides which one is big; it is told where the
/// focus is. Watch counts as part of the first row.
@MainActor
@Observable
final class SpotlightPage: TVPage {
    private(set) var snapshot = SpotlightSnapshot()
    private(set) var shelves = Shelves()
    @ObservationIgnored var didChange: () -> Void = {}

    private enum Part {
        case watch, message, rows
    }

    /// Where the focus was last.
    private var last = Part.watch
    private var isInRows: Bool { last == .rows }
    @ObservationIgnored private let feed: any SpotlightFeed

    init(feed: any SpotlightFeed) {
        self.feed = feed
    }

    // MARK: - Focus

    var spot: TVSpot {
        switch snapshot.page {
        case .loading: .loading
        case .channels:
            switch last {
            case .rows: shelves.current.map(resting) ?? .watch
            case .message where failed != nil: .tryAgain
            default: .watch
            }
        default: .answer
        }
    }

    /// The big channel stays where it is.
    let down: CGFloat = 0

    var above: Above? {
        if isInRows { return .spot(shelves.above.map(resting) ?? .watch) }
        return spot == .watch && failed != nil ? .spot(.tryAgain) : .menu
    }

    /// While a row slides, the card to the left may still be off the screen, and the menu would be taken for it.
    var isBesideMenu: Bool { !isInRows || shelves.current?.index == 0 }

    func has(_ spot: TVSpot) -> Bool {
        guard case .channels = snapshot.page else { return spot == self.spot }
        switch spot {
        case .watch: return true
        case .tryAgain: return failed != nil
        case let .inRow(id, card):
            guard let shelf = shelves.rows.first(where: { $0.id == id }) else { return false }
            return card.map(shelf.cards.contains) ?? shelf.cards.isEmpty
        default: return false
        }
    }

    /// A row is entered at the card where it was left, so that going up to Watch and down again changes nothing.
    func canFocus(_ spot: TVSpot, from focused: TVSpot?) -> Bool {
        switch spot {
        case .watch: return shelves.row == 0
        case .tryAgain:
            if case .inRow = focused { return false }
            return true
        case let .inRow(id, _):
            if case .inRow(id, _) = focused { return true }
            return shelves.rows.first { $0.id == id }.map(resting) == spot
        default: return true
        }
    }

    func focusMoved(to spot: TVSpot, byViewer: Bool) {
        switch spot {
        case let .inRow(row, card):
            last = .rows
            shelves.focus(row: row, card: card)
            feed.focus(row: row, channel: card)
        case .watch:
            last = .watch
            shelves.leapToFirstRow()
            if let first = shelves.rows.first { feed.focus(row: first.id, channel: nil) }
        default:
            last = spot == .tryAgain ? .message : .watch
        }
    }

    func startOver() {
        last = .watch
        shelves.startOver()
        if let first = shelves.rows.first { feed.focus(row: first.id, channel: first.focusedID) }
    }

    private func resting(in shelf: Shelves.Shelf) -> TVSpot { .inRow(shelf.id, shelf.focusedID) }

    // MARK: - The channels

    func follow() async {
        await feed.follow { state in
            snapshot = SpotlightSnapshot(state, after: snapshot)
            shelves.update(snapshot.rows.map { .init(id: $0.id, cards: $0.channels.map(\.id)) }, isInUse: isInRows)
            didChange()
        }
    }

    /// The service whose channels are missing.
    var failed: Service? {
        guard case let .channels(notResponding) = snapshot.page else { return nil }
        return notResponding
    }

    /// Asks only the service that failed.
    func tryAgain() {
        if let failed { feed.retry(failed) }
    }

    /// The button of a message. Only everything can be asked for again here.
    func answer() {
        feed.refresh()
    }
}
