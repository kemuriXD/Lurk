import SwiftUI

/// The sizes of text that only chat has.
enum ChatText {
    static let message = TextToken(size: 16, weight: .regular, line: 1.3, tracking: 0)
    static let title = TextToken(size: 19, weight: .semibold, line: nil, tracking: 0)
    static let head = TextToken(size: 14, weight: .medium, line: 1.3, tracking: 0)
    static let small = TextToken(size: 14, weight: .regular, line: 1.3, tracking: 0)
    static let answer = TextToken(size: 15, weight: .medium, line: 1.3, tracking: 0)
    static let rules = TextToken(size: 13, weight: .medium, line: 1.3, tracking: 0)
}

/// An icon and a few words in one line.
struct ChatLine: View {
    let icon: IconName
    let text: String
    let style: TextToken
    let gap: CGFloat
    var iconColour: Color?
    var colour: Color?
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: gap.inChat) {
            Icon(name: icon, side: CGFloat(16).inChat).foregroundStyle(iconColour ?? colour ?? colors.textQuiet)
            Text(text).textStyle(style).foregroundStyle(colour ?? colors.textQuiet)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .accessibilityElement(children: .combine)
    }
}

/// Nobody has written yet.
struct QuietChat: View {
    var colour: Color?
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: CGFloat(12).inChat) {
            Icon(name: .chat, side: CGFloat(34).inChat).foregroundStyle(colour ?? colors.textQuiet)
            VStack(spacing: CGFloat(5).inChat) {
                Text("It's quiet in here").textStyle(ChatText.title).foregroundStyle(colors.text)
                Text("New messages show up as people write.")
                    .textStyle(ChatText.small).foregroundStyle(colour ?? colors.textQuiet)
            }
        }
        .multilineTextAlignment(.center)
        .padding(.horizontal, CGFloat(16).inChat)
        .accessibilityElement(children: .combine)
    }
}

/// The chat has lost its connection. What was there stays.
struct ReconnectingPill: View {
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(10).inChat) {
            Icon(name: .sync, side: CGFloat(18).inChat)
            Text("Reconnecting to chat").textStyle(ChatText.answer)
        }
        .foregroundStyle(Tokens.dark.background)
        .padding(.leading, CGFloat(14).inChat)
        .padding(.trailing, CGFloat(18).inChat)
        .frame(minHeight: CGFloat(42).inChat)
        .background(Tokens.dark.accent, in: Capsule())
        .accessibilityElement(children: .combine)
        .transition(.opacity)
    }
}
