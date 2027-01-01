import SwiftUI

/// The message that one service isn't responding, in the middle of the page and `top` from its upper edge. Reached from
/// anywhere below, so what takes the press is as wide as the page.
struct ServiceMessage: View {
    let failed: Service?
    let top: CGFloat
    let focus: TVFocus
    let tryAgain: () -> Void

    var body: some View {
        if let failed {
            MessagePill(text: "\(failed.name) isn't responding", focus: focus, action: tryAgain)
                .frame(width: Tokens.Space.TV.contentWidth.onTV)
                .focusGroup()
                .padding(.leading, Tokens.Space.TV.contentStart.onTV)
                .padding(.top, top.onTV)
                .transition(.modifier(active: Leaving(isGone: true), identity: Leaving(isGone: false)))
        }
    }

    /// It fades, but takes no press any more from the moment it is over. The focus would go down with it.
    private struct Leaving: ViewModifier {
        let isGone: Bool

        func body(content: Content) -> some View { content.opacity(isGone ? 0 : 1).disabled(isGone) }
    }
}

/// Says in a few words what is wrong while the page can still be used, with a button to try it again.
private struct MessagePill: View {
    let text: String
    let focus: TVFocus
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(12).onTV) {
            Icon(name: .alert, side: CGFloat(20).onTV).foregroundStyle(Self.alert)
            Text(text)
                .textStyle(Self.text)
                .foregroundStyle(colors.text)
                .fixedSize()
                .padding(.trailing, CGFloat(10).onTV)
            TVButton(spot: .tryAgain, focus: focus, action: action) { isFocused in
                Text("Try again")
                    .textStyle(Self.button)
                    .foregroundStyle(isFocused ? colors.onText : colors.text)
                    .fixedSize()
                    .padding(.horizontal, CGFloat(18).onTV)
                    .frame(height: CGFloat(34).onTV)
                    .background(isFocused ? colors.text : .white.opacity(0.14), in: Capsule())
            }
        }
        .padding(.leading, CGFloat(20).onTV)
        .padding(.trailing, CGFloat(7).onTV)
        .frame(height: CGFloat(48).onTV)
        .lurkGlass(in: Capsule(), over: .page)
    }

    private static let text = TextToken(size: 16, weight: .medium, line: nil, tracking: 0)
    private static let button = TextToken(size: 15, weight: .semibold, line: nil, tracking: 0)
    private static let alert = Color(.sRGB, red: 0xF5 / 255, green: 0xB8 / 255, blue: 0x4B / 255)
}
