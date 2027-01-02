import Foundation

/// What has to happen to the list on screen to show other rows.
enum ChatChange: Equatable {
    case nothing
    /// The oldest `gone` leave, `new` come at the end, and those at `changed` (counted in the new list) look different.
    case step(gone: Int, new: Int, changed: [Int])
    /// Too different to be told step by step.
    case everything

    /// `same` says whether a row that is in both still looks the same.
    init<Row>(from old: [Row], to new: [Row], id: (Row) -> String, same: (Row, Row) -> Bool) {
        guard let first = new.first, let gone = old.firstIndex(where: { id($0) == id(first) }) else {
            self = old.isEmpty && new.isEmpty ? .nothing : .everything
            return
        }
        let kept = old.count - gone
        guard kept <= new.count else {
            self = .everything
            return
        }
        var changed: [Int] = []
        for index in 0..<kept {
            let before = old[gone + index]
            let after = new[index]
            if same(before, after) { continue }
            guard id(before) == id(after) else {
                self = .everything
                return
            }
            changed.append(index)
        }
        let more = new.count - kept
        self = gone == 0 && more == 0 && changed.isEmpty ? .nothing : .step(gone: gone, new: more, changed: changed)
    }
}
