import SwiftUI

/// What a page says instead of a list: an icon, a title, a few words and buttons, with equal gaps between them.
struct PageMessage<Buttons: View>: View {
    var icon: IconName?
    let title: String
    var text: String?
    @ViewBuilder let buttons: Buttons
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: Tokens.Space.Phone.messageGap) {
            if let icon {
                Icon(name: icon, side: 44).foregroundStyle(colors.textQuiet)
            }
            Text(title)
                .textStyle(Tokens.Text.Phone.message)
                .foregroundStyle(colors.text)
                .toLetters(Tokens.Text.Phone.message)
                .frame(maxWidth: 310)
                .accessibilityAddTraits(.isHeader)
            if let text {
                Text(text)
                    .textStyle(Tokens.Text.Phone.body)
                    .foregroundStyle(colors.textQuiet)
                    .toLetters(Tokens.Text.Phone.body)
                    .frame(maxWidth: 300)
            }
            VStack(spacing: 12) { buttons }
        }
        .multilineTextAlignment(.center)
        .fixedSize(horizontal: false, vertical: true)
        .padding(.horizontal, Tokens.Space.Phone.margin)
    }
}

private struct OnGlass: ViewModifier {
    let isOn: Bool

    @ViewBuilder
    func body(content: Content) -> some View {
        if isOn { content.lurkGlass(in: Capsule(), over: .video) } else { content }
    }
}

/// A button of a message.
struct MessageButton: View {
    enum Look {
        /// The one thing to do.
        case main
        case quiet
        /// Over a video.
        case glass
        case twitch
        case kick
    }

    let title: String
    var look = Look.main
    /// The service whose mark stands before the words.
    var mark: Service?
    /// Buttons that stand under each other are as wide as each other.
    var isWide = false
    /// How high it is drawn. A finger may land on more than that.
    var height: CGFloat = 56
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                if let mark {
                    Icon(name: mark == .twitch ? .twitch : .kick, side: 20).foregroundStyle(markColour)
                }
                Text(title).textStyle(Tokens.Text.Phone.button).foregroundStyle(words)
            }
            .padding(.horizontal, 20)
            .frame(maxWidth: isWide ? 300 : nil, minHeight: height)
            .background(fill, in: Capsule())
            .modifier(OnGlass(isOn: look == .glass))
            .contentShape(Capsule())
            .fingerSized(drawn: CGSize(width: .infinity, height: height))
        }
        .buttonStyle(PressStyle(kind: .button))
        .drawn(CGSize(width: .infinity, height: height))
    }

    private var fill: Color {
        switch look {
        case .main: colors.text
        case .quiet: colors.surface
        case .glass: .clear
        case .twitch: colors.twitch
        case .kick: colors.kick
        }
    }

    private var words: Color {
        switch look {
        case .main: colors.onText
        case .quiet: colors.text
        case .glass: colors.onVideo
        case .twitch: colors.onTwitch
        case .kick: colors.onKick
        }
    }

    /// On its own button a mark has the words' colour. Elsewhere it has the service's.
    private var markColour: Color {
        guard look == .main, let mark else { return words }
        return mark == .twitch ? colors.twitch : colors.kick
    }
}
