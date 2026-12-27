import SwiftUI

private struct HoldsStillKey: EnvironmentKey {
    static let defaultValue = false
}

extension EnvironmentValues {
    /// Keeps everything that moves by itself at rest, so that a picture of a page is the same every time.
    var holdsStill: Bool {
        get { self[HoldsStillKey.self] }
        set { self[HoldsStillKey.self] = newValue }
    }
}
