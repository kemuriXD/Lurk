import SwiftUI

/// Pulling the list down asks for it again. Drawn here and not the system's, whose spinner stands elsewhere.
enum PullToRefresh {
    static let distance: CGFloat = 70

    /// A pull counts when the finger lets go far enough.
    static func releases(from old: ScrollPhase, to new: ScrollPhase, pulled: CGFloat) -> Bool {
        old == .interacting && new != .interacting && pulled >= distance
    }

    /// How far a list is pulled past its top.
    static func pulled(_ geometry: ScrollGeometry) -> CGFloat {
        max(0, -(geometry.contentOffset.y + geometry.contentInsets.top))
    }
}
