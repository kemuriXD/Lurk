import SwiftUI

extension View {
    /// The page fades out towards its lower end, behind the bar: into black, or into the ground of a light page.
    func fadesUnderTheBar() -> some View {
        overlay { FadeUnderBar() }
    }
}

private struct FadeUnderBar: View {
    @Environment(\.colors) private var colors
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let end = scheme == .dark ? Color.black : colors.background
        LinearGradient(colors: [end.opacity(0), end.opacity(0.85)], startPoint: .top, endPoint: .bottom)
            .frame(height: 166)
            .frame(maxHeight: .infinity, alignment: .bottom)
            // Measured from the end of the screen, however much of it the bar takes.
            .ignoresSafeArea(edges: .bottom)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}
