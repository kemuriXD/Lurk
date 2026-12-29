import SwiftUI

/// In the middle of the video while there is nothing to see: what is going on, and what can be done about it.
struct VideoMessage: View {
    let watch: WatchModel
    let snapshot: WatchSnapshot
    let gap: CGFloat
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: gap) {
            switch snapshot.stage {
            case .reconnecting:
                Spinner(side: 34, line: 2.2).accessibilityHidden(true)
                title("Reconnecting", Tokens.Text.Phone.name)
                MessageButton(title: "Reload", look: .glass, height: 36) { watch.reload() }.reads(.action)
            case .wontPlay:
                title("This stream won't play", Tokens.Text.Phone.sheet)
                Text("\(snapshot.channel.service.name) is not sending a picture right now")
                    .textStyle(VideoText.note)
                    .foregroundStyle(colors.textQuiet)
                    .toLetters(VideoText.note)
                    .reads(.middle)
                MessageButton(title: "Try again", look: .glass, height: 38) { watch.tryAgain() }.reads(.action)
            case .ended:
                title("The stream has ended", Tokens.Text.Phone.sheet)
                MessageButton(title: "Go to channel", look: .glass, height: 38) {}
                    .later(.channelPage)
                    .reads(.action)
            case .starting, .playing, .paused:
                Spinner(side: 34, line: 2.2)
                    .accessibilityElement()
                    .accessibilityLabel("Loading")
                    .reads(.middle)
            }
        }
        .multilineTextAlignment(.center)
        .padding(.horizontal, Tokens.Space.Phone.margin)
    }

    private func title(_ words: String, _ style: TextToken) -> some View {
        Text(words)
            .textStyle(style)
            .foregroundStyle(colors.onVideo)
            .toLetters(style)
            .reads(.middle)
    }
}
