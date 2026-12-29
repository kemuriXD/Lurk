import SwiftUI

/// A page's title with what stands beside it.
struct TVHeader<Beside: View>: View {
    let title: String
    @ViewBuilder let beside: Beside
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(24).onTV) {
            Text(title)
                .textStyle(Tokens.Text.TV.page)
                .foregroundStyle(colors.text)
                .fixedSize()
                .accessibilityAddTraits(.isHeader)
            beside
        }
        .frame(width: Tokens.Space.TV.contentWidth.onTV, height: CGFloat(39).onTV, alignment: .leading)
        .focusGroup()
        .padding(.top, CGFloat(30).onTV)
        .padding(.leading, Tokens.Space.TV.contentStart.onTV)
    }
}

/// A page tab or a filter. What is chosen is white, and the line around one says that it has the focus.
struct TVChip: View {
    let title: String
    let isChosen: Bool
    let isFocused: Bool
    @Environment(\.colors) private var colors

    private static let line = CGFloat(3).onTV

    var body: some View {
        Text(title)
            .textStyle(Tokens.Text.TV.chip)
            .foregroundStyle(isChosen ? colors.onText : colors.text)
            .fixedSize()
            .padding(.horizontal, CGFloat(14).onTV)
            .frame(height: CGFloat(33).onTV)
            .background(isChosen ? colors.text : colors.surface, in: Capsule())
            .overlay {
                Capsule()
                    .inset(by: -Self.line * 1.5)
                    .stroke(.white, lineWidth: Self.line)
                    .opacity(isFocused ? 1 : 0)
            }
    }
}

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
            if marks.count == 1 {
                Icon(name: marks[0] == .twitch ? .twitch : .kick, side: CGFloat(20).onTV)
                    .foregroundStyle(marks[0] == .twitch ? colors.twitch : colors.kick)
            } else if !marks.isEmpty {
                HStack(spacing: CGFloat(-6).onTV) {
                    ForEach(marks, id: \.name) { PlatformBadge(service: $0, side: CGFloat(20).onTV) }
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

/// What a page says instead of a list, in the middle beside the menu, with equal gaps measured from the letters.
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

/// A line in the corner about something that goes wrong while the list can still be used.
struct TVNotice: View {
    let text: String
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(10).onTV) {
            Icon(name: .alert, side: CGFloat(20).onTV)
            Text(text).textStyle(Tokens.Text.TV.chip).fixedSize()
        }
        .foregroundStyle(colors.text)
        .padding(.leading, CGFloat(16).onTV)
        .padding(.trailing, CGFloat(20).onTV)
        .frame(height: CGFloat(40).onTV)
        .background(colors.surfaceHigh, in: RoundedRectangle(cornerRadius: CGFloat(18).onTV))
        .accessibilityElement(children: .combine)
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
