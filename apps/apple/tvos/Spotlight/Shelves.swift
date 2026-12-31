import CoreGraphics

/// The sizes of Spotlight, whose cards are a little smaller than those of Browse.
enum SpotlightSpace {
    static let start = Tokens.Space.TV.contentStart.onTV
    static let width = Tokens.Space.TV.contentWidth.onTV
    static let step = Tokens.Space.TV.spotlightStep.onTV
    static let picture = CGSize(
        width: Tokens.Space.TV.spotlightWidth.onTV, height: Tokens.Space.TV.spotlightHeight.onTV
    )
    static let title = Tokens.Space.TV.spotlightTitle.onTV
    static let row = Tokens.Space.TV.spotlightRow.onTV
    /// Between two cards of a row.
    static let gap = Shelves.column - picture.width
}

/// Rows of cards, one below the other. The row with the focus always comes to rest in the same place, and every row
/// down moves them all by the same step. Along a row the cards stand still until the next one isn't wholly in view.
struct Shelves: Equatable {
    struct Content: Equatable {
        let id: String
        let cards: [String]
    }

    struct Shelf: Equatable {
        let id: String
        fileprivate(set) var cards: [String]
        /// The card that has the focus, or had it last in this row.
        fileprivate(set) var index = 0
        /// The card at the start of the row.
        fileprivate(set) var first = 0
        /// The card that came where the row had waited.
        fileprivate(set) var heir: String?
        /// Nobody has been in the row yet: a new order of it starts at its first card too.
        fileprivate var isFresh = true

        /// nil while the row is on its way.
        var focusedID: String? { cards.indices.contains(index) ? cards[index] : nil }

        /// The cards to draw: what is in view, and enough beside it for the next press either way.
        var drawn: Range<Int> { max(0, first - 2)..<max(0, min(cards.count, first + Shelves.inView + 3)) }

        fileprivate mutating func focus(_ place: Int) {
            index = place
            first = min(max(first, index - Shelves.inView + 1), index)
        }
    }

    static let step = SpotlightSpace.step
    static let column = Tokens.Space.TV.spotlightCardStep.onTV
    /// How many cards of a row can be seen whole.
    static let inView = 3

    private(set) var rows: [Shelf] = []
    /// The row in its place.
    private(set) var row = 0
    /// Whether the rows got there in a leap. That isn't shown as a movement: nothing is drawn on the way.
    private(set) var leapt = false
    /// The row that still has the focus after a leap, until the focus has followed.
    private var leftBehind: Int?

    var above: Shelf? { rows.indices.contains(row - 1) ? rows[row - 1] : nil }
    var current: Shelf? { rows.indices.contains(row) ? rows[row] : nil }

    /// The rows to draw: the one in its place, and enough around it for quick presses.
    var drawn: [Int] {
        rows.indices.filter { abs($0 - row) <= 2 || $0 == leftBehind }
    }

    /// The focus has moved to a card, or to a row that is on its way.
    mutating func focus(row id: String, card: String?) {
        leftBehind = nil
        guard let place = rows.firstIndex(where: { $0.id == id }) else { return }
        if place != row {
            leapt = false
            row = place
        }
        guard let index = card.flatMap(rows[place].cards.firstIndex) else { return }
        rows[place].focus(index)
        rows[place].isFresh = false
    }

    /// Takes in new rows. The card with the focus keeps it wherever it is now, and so does the row. When either has
    /// gone, the one in its place takes over. While nobody is in the rows, the first one is in its place, even when it
    /// arrives after the others.
    mutating func update(_ new: [Content], isInUse: Bool = true) {
        guard new != rows.map({ Content(id: $0.id, cards: $0.cards) }) else { return }
        let focused = current?.id
        let old = Dictionary(rows.map { ($0.id, $0) }) { first, _ in first }
        rows = new.map { content in
            guard var shelf = old[content.id] else { return Shelf(id: content.id, cards: content.cards) }
            let place = shelf.isFresh ? 0 : shelf.focusedID.flatMap(content.cards.firstIndex)
            if shelf.cards.isEmpty { shelf.heir = content.cards.first }
            shelf.cards = content.cards
            shelf.focus(place ?? min(shelf.index, max(content.cards.count - 1, 0)))
            return shelf
        }
        leftBehind = nil
        let same = rows.firstIndex { $0.id == focused } ?? min(row, max(rows.count - 1, 0))
        let place = isInUse ? same : 0
        if place != row {
            leapt = true
            row = place
        }
    }

    /// Goes to the first row. The one that had the focus stays drawn until the focus has left it.
    mutating func leapToFirstRow() {
        guard row > 0 else { return }
        leftBehind = row
        leapt = row > 2
        row = 0
    }

    mutating func startOver() {
        leftBehind = nil
        leapt = true
        row = 0
        for index in rows.indices {
            rows[index].index = 0
            rows[index].first = 0
            rows[index].isFresh = true
        }
    }
}
