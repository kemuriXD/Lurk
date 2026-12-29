import SwiftUI

extension AnyTransition {
    /// How a notice comes: down from above, and out where it is. With less motion it only fades.
    static func notice(lessMotion: Bool) -> AnyTransition {
        .asymmetric(
            insertion: .offset(y: lessMotion ? 0 : -12).combined(with: .opacity).animation(.easeOut(duration: 0.2)),
            removal: .opacity.animation(.easeOut(duration: 0.15))
        )
    }
}

/// A line above a list about something that went wrong, with a way to try again.
struct Notice: View {
    let text: String
    let button: String
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: 10) {
            Icon(name: .alert, side: 20).foregroundStyle(colors.textQuiet)
            Text(text)
                .textStyle(Tokens.Text.Phone.number)
                .foregroundStyle(colors.text)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button(action: action) {
                Text(button)
                    .textStyle(Tokens.Text.Phone.button)
                    .foregroundStyle(colors.text)
                    .padding(.horizontal, 20)
                    .frame(minHeight: 44)
                    .background(colors.surfaceHigh, in: Capsule())
                    // The pill is 44 high as drawn, and takes a finger on 48.
                    .frame(minHeight: Tokens.Space.Phone.touch)
                    .contentShape(Rectangle())
            }
            .buttonStyle(PressStyle(kind: .button))
        }
        .padding(.leading, 16)
        .padding(.trailing, 8)
        .padding(.vertical, 6)
        .frame(minHeight: 60)
        .background(colors.surface, in: RoundedRectangle(cornerRadius: 14))
    }
}
