import SwiftUI

extension View {
    /// What scrolls keeps its edge: nothing lies over it that it would have to be blurred for.
    @ViewBuilder func plainEdges() -> some View {
        if #available(iOS 26, tvOS 26, *) { scrollEdgeEffectHidden(true, for: .all) } else { self }
    }
}
