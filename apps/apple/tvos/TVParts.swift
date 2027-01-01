import SwiftUI

/// A button of a message. The one with the focus is white.
struct TVPill: View {
    let title: String
    var marks: [Service] = []
    /// What it lies on without the focus. nil: the surface.
    var ground: Color?
    let isFocused: Bool
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(10).onTV) {
            if !marks.isEmpty {
                HStack(spacing: CGFloat(3).onTV) {
                    ForEach(marks, id: \.name) { mark in
                        PlatformLogo(
                            service: mark, side: CGFloat(marks.count == 1 ? 20 : 22).onTV,
                            ground: isFocused ? colors.text : colors.surface)
                    }
                }
            }
            Text(title)
                .textStyle(Tokens.Text.TV.button)
                .foregroundStyle(isFocused ? colors.onText : colors.text)
                .fixedSize()
        }
        .padding(.horizontal, CGFloat(22).onTV)
        .frame(height: CGFloat(44).onTV)
        .background(isFocused ? colors.text : ground ?? colors.surface, in: Capsule())
    }
}

/// What a page says instead of a list, in the middle of the screen, with equal gaps measured from the letters.
struct TVMessage<Buttons: View>: View {
    var icon: IconName?
    let title: String
    var text: String?
    @ViewBuilder let buttons: Buttons
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: Tokens.Space.TV.messageGap.onTV) {
            if let icon {
                Icon(name: icon, side: CGFloat(48).onTV).foregroundStyle(colors.textQuiet)
            }
            Text(title)
                .textStyle(Tokens.Text.TV.message)
                .foregroundStyle(colors.text)
                .toLetters(Tokens.Text.TV.message)
                .accessibilityAddTraits(.isHeader)
            if let text {
                Text(text)
                    .textStyle(Tokens.Text.TV.body)
                    .foregroundStyle(colors.textQuiet)
                    .toLetters(Tokens.Text.TV.body)
                    .frame(width: CGFloat(460).onTV)
            }
            HStack(spacing: CGFloat(12).onTV) { buttons }
        }
        .multilineTextAlignment(.center)
        .fixedSize()
        .frame(width: Tokens.Space.TV.contentWidth.onTV, height: CGFloat(540).onTV)
        .focusGroup()
        .padding(.leading, Tokens.Space.TV.contentStart.onTV)
    }
}

/// Drawn again each minute, for the running times on the cards.
struct EveryMinute<Content: View>: View {
    @ViewBuilder let content: (Date) -> Content
    @Environment(\.holdsStill) private var holdsStill

    var body: some View {
        if holdsStill {
            content(RunningTime.stillAt)
        } else {
            TimelineView(.everyMinute) { content($0.date) }
        }
    }
}
