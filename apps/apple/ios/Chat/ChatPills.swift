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

/// Something was sent away, and can be had back for a moment.
struct NoteBar: View {
    let note: ChatNote
    let undo: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Icon(name: note.icon, side: 20)
            Text(note.text).textStyle(Tokens.Text.Phone.filter)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button(action: undo) {
                Text("Undo").textStyle(Tokens.Text.Phone.button)
                    .foregroundStyle(Tokens.dark.text)
                    .fixedSize()
                    .padding(.horizontal, 14)
                    .frame(minHeight: 36)
                    .background(Tokens.dark.background, in: Capsule())
                    .fingerSized(drawn: CGSize(width: 66, height: 36))
            }
            .buttonStyle(PressStyle(kind: .button))
            .drawn(CGSize(width: 66, height: 36))
        }
        .foregroundStyle(Tokens.dark.background)
        .padding(.leading, 18)
        .padding(.trailing, 8)
        .padding(.vertical, 8)
        .frame(minHeight: 52)
        .background(Tokens.dark.accent, in: RoundedRectangle(cornerRadius: 26))
        .transition(.opacity)
    }
}
