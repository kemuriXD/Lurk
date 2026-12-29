import SwiftUI

/// Keeps what is being read where it is when a new list comes in. Older systems guess the heights of rows they have
/// not made, and their own holding can move the list by rows, so the place is noted and put back.
@MainActor
final class ReadingPlace {
    private struct Held {
        let id: String
        /// How far under the top of the list the row stood.
        let top: CGFloat
        let height: CGFloat
    }

    /// How far the list is scrolled. Noted as it moves, and draws nothing.
    var offset: CGFloat = 0
    /// How much of the list is seen at once.
    var height: CGFloat = 0
    private var rows: [String: CGRect] = [:]
    private var held: Held?

    func note(_ id: String, at frame: CGRect) {
        rows[id] = frame
    }

    func forget(_ id: String) {
        rows[id] = nil
    }

    /// Notes the first whole row on screen that the new list still has. At the top of the list nothing is held, so
    /// that what is new comes into sight.
    func hold(staying ids: Set<String>) {
        held = nil
        guard offset > 0.5 else { return }
        let seen = rows.filter { $0.value.minY >= 0 && $0.value.maxY <= height && ids.contains($0.key) }
        guard let first = seen.min(by: { $0.value.minY < $1.value.minY }) else { return }
        held = Held(id: first.key, top: first.value.minY, height: first.value.height)
    }

    /// Brings the held row back to where it was: first by its name, which finds it wherever it went, and then by
    /// what is still left, since naming a place is not exact on every system.
    func restore(_ position: Binding<ScrollPosition>) {
        guard let held else { return }
        self.held = nil
        let anchor = UnitPoint(x: 0.5, y: held.top / (height - held.height))
        position.wrappedValue.scrollTo(id: held.id, anchor: anchor)
        Task {
            try? await Task.sleep(for: .milliseconds(30))
            guard let now = rows[held.id], abs(now.minY - held.top) > 0.5 else { return }
            position.wrappedValue.scrollTo(y: offset + now.minY - held.top)
        }
    }
}
