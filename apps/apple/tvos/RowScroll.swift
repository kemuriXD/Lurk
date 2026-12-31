import SwiftUI

/// A grid that scrolls by whole rows. The first row rests under the header. The header goes away with it, and every row
/// further down comes to rest near the top. At its end the grid stops while the last row still has one above it.
struct RowScroll: Equatable {
    static let columns = 3
    static let step = Tokens.Space.TV.channelStep.onTV
    static let slide = Animation.easeOut(duration: 0.25)

    private(set) var ids: [String] = []
    /// The place of the card that has the focus, or had it last.
    private(set) var index = 0
    /// The row in the place of the one with the focus.
    private(set) var top = 0
    /// Whether the grid got to `top` in a leap. That isn't shown as a movement: nothing is drawn on the way.
    private(set) var leapt = false
    /// The viewer hasn't moved in the list yet: another one starts at its first card too.
    private(set) var isFresh = true

    var row: Int { index / Self.columns }
    var focusedID: String? { ids.indices.contains(index) ? ids[index] : nil }
    var isAtFirstRow: Bool { row == 0 }
    var column: Int { index % Self.columns }
    var above: String? { row > 0 ? ids[index - Self.columns] : nil }

    /// How far the page has moved up.
    var down: CGFloat {
        top == 0 ? 0 : (Tokens.Space.TV.firstRow - Tokens.Space.TV.rowTop).onTV + CGFloat(top) * Self.step
    }

    /// As high as all of its rows.
    var height: CGFloat { CGFloat(max(rows, 1)) * Self.step }

    /// Whether the end of what is loaded is near.
    var isNearEnd: Bool { row + 3 >= rows }

    /// The cards to draw: what is on the screen, and enough around it for the next press either way.
    var drawn: [Int] {
        let first = max(0, top - 2) * Self.columns
        let end = min(ids.count, (top + 4) * Self.columns)
        return first < end ? Array(first..<end) : []
    }

    private var rows: Int { Self.rows(ids.count) }

    /// The focus has moved to a card. Where it was only put there, the viewer hasn't moved yet.
    mutating func focus(_ id: String, byViewer: Bool = true) {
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
        index = place
        if row != before || top >= max(rows, 1) { move(to: place, leaping: true) }
    }

    mutating func startOver() {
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

    private static func rows(_ count: Int) -> Int { (count + columns - 1) / columns }
}
