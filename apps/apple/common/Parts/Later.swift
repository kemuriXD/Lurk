import SwiftUI

extension View {
    /// A control whose page comes later: in its place, dimmed, not to be pressed, and said so to VoiceOver.
    @ViewBuilder
    func later(_ feature: ComingLater) -> some View {
        if feature.isReady {
            self
        } else {
            opacity(0.4)
                .allowsHitTesting(false)
                .accessibilityRemoveTraits(.isButton)
                .accessibilityValue("Not available yet")
        }
    }
}
