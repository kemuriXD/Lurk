import SwiftUI

/// Floats over the messages and takes the viewer to the newest one.
struct ChatPill: View {
    let icon: IconName
    let text: String
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Icon(name: icon, side: 20)
                Text(text).textStyle(Tokens.Text.Phone.button).monospacedDigit()
            }
            .foregroundStyle(colors.onText)
            .padding(.leading, 14)
            .padding(.trailing, 18)
            .frame(minHeight: 42)
            .background(colors.text, in: Capsule())
            .shadow(color: .black.opacity(0.35), radius: 7, y: 4)
            .fingerSized(drawn: CGSize(width: 186, height: 42))
        }
        .buttonStyle(PressStyle(kind: .button))
        .drawn(CGSize(width: 186, height: 42))
        .transition(.opacity)
    }
}

/// A notice was sent away, and can be had back for a moment.
struct DismissedBar: View {
    let name: String
    let undo: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Text("\(name) dismissed").textStyle(ChatText.answer)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button(action: undo) {
                Text("Undo").textStyle(Tokens.Text.Phone.button)
                    .frame(minWidth: Tokens.Space.Phone.touch, minHeight: Tokens.Space.Phone.touch)
                    .contentShape(Rectangle())
            }
            .buttonStyle(PressStyle(kind: .button))
        }
        .foregroundStyle(Tokens.dark.background)
        .padding(.leading, 18)
        .padding(.trailing, 12)
        .frame(minHeight: 52)
        .background(Tokens.dark.accent, in: RoundedRectangle(cornerRadius: 16))
        .transition(.opacity)
    }
}
