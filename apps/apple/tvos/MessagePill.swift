import SwiftUI

/// Says in a few words what is wrong while the page can still be used, with a button to try it again.
struct MessagePill: View {
    let text: String
    let focus: TVFocus
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(10).onTV) {
            Icon(name: .alert, side: CGFloat(16).onTV).foregroundStyle(Self.alert)
            Text(text).textStyle(Tokens.Text.TV.chip).foregroundStyle(colors.text).fixedSize()
            TVButton(spot: .tryAgain, focus: focus, action: action) { isFocused in
                Text("Try again")
                    .textStyle(Tokens.Text.TV.chip)
                    .foregroundStyle(isFocused ? colors.onText : colors.text)
                    .fixedSize()
                    .padding(.horizontal, CGFloat(14).onTV)
                    .frame(height: CGFloat(32).onTV)
                    .background(isFocused ? colors.text : .white.opacity(0.14), in: Capsule())
            }
        }
        .padding(.leading, CGFloat(14).onTV)
        .padding(.trailing, CGFloat(5).onTV)
        .frame(height: CGFloat(42).onTV)
        .lurkGlass(in: Capsule(), over: .page)
    }

    private static let alert = Color(.sRGB, red: 0xF5 / 255, green: 0xB8 / 255, blue: 0x4B / 255)
}
