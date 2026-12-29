import SwiftUI

extension View {
    /// A control whose page comes later: in its place, dimmed, not to be pressed, and said so to VoiceOver.
    func later(_ feature: ComingLater) -> some View {
        notYet(!feature.isReady)
    }

    /// The same for a control that isn't one of the core's features, or that dims itself.
    @ViewBuilder
    func notYet(_ isMissing: Bool, isDimmed: Bool = true) -> some View {
        if isMissing {
            opacity(isDimmed ? 0.4 : 1)
                .allowsHitTesting(false)
                .accessibilityRemoveTraits(.isButton)
                .accessibilityValue("Not available yet")
        } else {
            self
        }
    }
}
