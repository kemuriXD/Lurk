import SwiftUI

/// What there is to say while there is no picture, in the middle of a dimmed screen, and other channels below it.
struct TVWatchMessage: View {
    let focus: WatchFocus
    /// That of the picture, which may have chat beside it.
    let width: CGFloat
    @Environment(\.colors) private var colors

    private static let waiting = TextToken(size: 24, weight: .semibold, line: nil, tracking: 0)

    private var snapshot: WatchSnapshot { focus.remote.snapshot }

    var body: some View {
        ZStack(alignment: .topLeading) {
            colors.background.opacity(snapshot.stage.isOver ? 0.88 : 0.7)
                .frame(width: width)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
            VStack(spacing: CGFloat(24).onTV) { message }
                .frame(width: width)
                .focusGroup()
                .frame(height: TVWatch.size.height)
            if snapshot.stage.isOver, !snapshot.others.isEmpty { SwitchTiles(focus: focus) }
        }
        // Nobody presses anything for these to appear, so they are read out by themselves.
        .onChange(of: words, initial: true) { _, words in
            if let words { AccessibilityNotification.Announcement(words).post() }
        }
    }

    @ViewBuilder private var message: some View {
        switch snapshot.stage {
        case .reconnecting:
            VideoSpinner().accessibilityHidden(true)
            title(Self.waiting)
            answer("Reload")
        case .wontPlay:
            title(Tokens.Text.TV.videoMessage)
            Text("\(snapshot.channel.service.name) is not sending a picture right now")
                .textStyle(Tokens.Text.TV.body)
                .foregroundStyle(colors.textQuiet)
                .toLetters(Tokens.Text.TV.body)
            answer("Try again")
        case .ended:
            title(Tokens.Text.TV.videoMessage)
            TVPill(title: "Go to channel", ground: Self.ground, isFocused: false)
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(.isButton)
                .later(.channelPage)
        case .starting, .playing, .paused:
            VideoSpinner()
        }
    }

    private static let ground = Color.white.opacity(0.14)

    private var words: String? {
        switch snapshot.stage {
        case .reconnecting: "Reconnecting"
        case .wontPlay: "This stream won't play"
        case .ended: "The stream has ended"
        case .starting, .playing, .paused: nil
        }
    }

    private func title(_ style: TextToken) -> some View {
        Text(words ?? "")
            .textStyle(style)
            .foregroundStyle(colors.onVideo)
            .toLetters(style)
            .accessibilityAddTraits(.isHeader)
    }

    private func answer(_ title: String) -> some View {
        WatchButton(spot: .answer, focus: focus) {
            TVPill(title: title, ground: Self.ground, isFocused: focus.remote.spot == .answer)
        }
        .accessibilityLabel(title)
    }
}
