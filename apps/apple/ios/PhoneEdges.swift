import SwiftUI

/// The room the drawings leave at the top and bottom of the screen, from what the device reports.
struct PhoneEdges: Equatable {
    var top: CGFloat
    /// Under the bottom bar.
    var bottom: CGFloat

    init(_ insets: EdgeInsets) {
        // A small iPhone's status bar is 20 high, and the drawing leaves 32.
        top = max(insets.top, 32)
        bottom = insets.bottom > 0 ? 28 : 16
    }
}

private struct ScreenInsetsKey: EnvironmentKey {
    static let defaultValue: EdgeInsets? = nil
}

extension EnvironmentValues {
    /// Set to show a page as on another screen than the one it is on.
    var screenInsets: EdgeInsets? {
        get { self[ScreenInsetsKey.self] }
        set { self[ScreenInsetsKey.self] = newValue }
    }
}
