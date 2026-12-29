import SwiftUI

extension View {
    /// The controls stay for good while VoiceOver or Switch Control is on, and the core asks about that only at a
    /// press. So turning one of them on or off counts as one. Otherwise the controls would go too early, or never.
    func countsControlsTimeAnew(for watch: WatchModel) -> some View {
        let center = NotificationCenter.default
        return
            self
            .onReceive(center.publisher(for: UIAccessibility.voiceOverStatusDidChangeNotification)) { _ in
                watch.press()
            }
            .onReceive(center.publisher(for: UIAccessibility.switchControlStatusDidChangeNotification)) { _ in
                watch.press()
            }
    }
}
