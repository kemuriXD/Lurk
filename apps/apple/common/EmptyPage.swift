import SwiftUI

/// A page with nothing on it yet.
struct EmptyPage: View {
    @Environment(\.colors) private var colors

    var body: some View {
        colors.background.ignoresSafeArea()
    }
}
