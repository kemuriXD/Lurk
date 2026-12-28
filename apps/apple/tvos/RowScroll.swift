import CoreGraphics

/// A grid that scrolls by whole rows. The row with the focus always comes to rest right under the header, and every
/// row down moves the grid by the same step. At its end the grid stops while the last row still has one above it.
struct RowScroll: Equatable {
    static let columns = 4
    static let step = Tokens.Space.TV.channelStep.onTV

    private(set) var ids: [String] = []
    /// The place of the card that has the focus, or had it last.
    private(set) var index = 0
    /// The row under the header.
    private(set) var top = 0
    /// Whether the grid got to `top` in a leap. That isn't shown as a movement: nothing is drawn on the way.
    private(set) var leapt = false
    /// The viewer hasn't moved in the list yet: another one starts at its first card too.
    private(set) var isFresh = true
    /// Where the focus still is after a leap, until it has followed.
    private var leftBehind: Int?

    var row: Int { index / Self.columns }
    var focusedID: String? { ids.indices.contains(index) ? ids[index] : nil }
    var isAtFirstRow: Bool { row == 0 }

    /// Whether the end of what is loaded is near.
    var isNearEnd: Bool { row + 3 >= rows }

    /// The cards to draw: what is on the screen, and enough around it for the next press either way.
    var drawn: [Int] {
        let near = cards(inRows: top - 2...top + 3)
        guard let leftBehind else { return near }
        let row = leftBehind / Self.columns
        return Set(near).union(cards(inRows: row...row)).sorted()
    }

    private var rows: Int { Self.rows(ids.count) }

    /// The focus has moved to a card. Where it was only put there, the viewer hasn't moved yet.
    mutating func focus(_ id: String, byViewer: Bool = true) {
        leftBehind = nil
        if byViewer { isFresh = false }
        guard id != focusedID, let place = ids.firstIndex(of: id) else { return }
        move(to: place)
    }

    /// Takes in a new list. The card with the focus keeps it wherever it is now, and when it has gone, the one in its
    /// place takes over.
    mutating func update(_ new: [String]) {
        guard new != ids else { return }
        let before = row
        let place = isFresh ? 0 : focusedID.flatMap(new.firstIndex) ?? min(index, max(new.count - 1, 0))
        ids = new
        leftBehind = nil
        index = place
        if row != before || top >= max(rows, 1) { move(to: place, leaping: true) }
    }

    /// Goes to the first row, in the same column. The card that had the focus stays drawn until the focus has left it.
    mutating func leapToFirstRow() {
        leftBehind = index
        move(to: index % Self.columns, leaping: row > 2)
    }

    mutating func startOver() {
        leftBehind = nil
        isFresh = true
        move(to: 0, leaping: true)
    }

    private mutating func move(to place: Int, leaping: Bool = false) {
        index = place
        let next = max(0, min(row, rows - 2))
        guard next != top else { return }
        leapt = leaping
        top = next
    }

    private func cards(inRows wanted: ClosedRange<Int>) -> [Int] {
        let first = max(0, wanted.lowerBound) * Self.columns
        let end = min(ids.count, (wanted.upperBound + 1) * Self.columns)
        return first < end ? Array(first..<end) : []
    }

    private static func rows(_ count: Int) -> Int { (count + columns - 1) / columns }
}
