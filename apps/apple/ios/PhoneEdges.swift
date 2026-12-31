import SwiftUI

/// The room the drawings leave over a video that stands upright, from what the device reports.
struct PhoneEdges: Equatable {
    var top: CGFloat

    init(_ insets: EdgeInsets) {
        // A small iPhone's status bar is 20 high, and the drawing leaves 32.
        top = max(insets.top, 32)
    }
}
