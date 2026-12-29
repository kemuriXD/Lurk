import SwiftUI

/// Everything over the picture while the controls are up, and the message there when it doesn't play.
struct VideoControls: View {
    let watch: WatchModel
    let snapshot: WatchSnapshot
    let turning: Turning
    let isSideways: Bool
    let insets: EdgeInsets

    var body: some View {
        ZStack {
            VideoShade(stage: snapshot.stage, isSideways: isSideways)
            VStack(spacing: 0) {
                top
                Spacer(minLength: 0)
                if isSideways || snapshot.stage.hasControls { bottom }
            }
            .padding(.horizontal, isSideways ? max(insets.leading, insets.trailing, 18) : Tokens.Space.Phone.margin)
            .padding(.top, isSideways ? 14 : 16)
            .padding(.bottom, isSideways ? (insets.bottom > 0 ? 24 : 22) : 16)
            if snapshot.stage.hasControls {
                playPause
            } else {
                VideoMessage(watch: watch, snapshot: snapshot, gap: isSideways ? 20 : 16)
            }
        }
    }

    private var top: some View {
        HStack(alignment: .top, spacing: 26) {
            HStack(alignment: .top, spacing: 14) {
                IconButton(name: .down, side: 26, label: "Close stream") { watch.close() }
                    .reads(.close)
                    .padding(.top, isSideways ? 8 : 0)
                if isSideways { ChannelOverVideo(channel: snapshot.channel) }
            }
            Spacer(minLength: 0)
            HStack(spacing: 26) {
                IconButton(name: .pip, label: "Picture in picture") {}
                    .later(.pip)
                    .reads(.pip)
                IconButton(name: .sliders, label: "Player settings") {}
                    .later(.playerMenu)
                    .reads(.settings)
            }
            .padding(.top, isSideways ? 6 : 0)
        }
    }

    private var bottom: some View {
        HStack(spacing: 26) {
            if !snapshot.stage.isOver, snapshot.stage != .starting { liveGroup }
            Spacer(minLength: 0)
            if isSideways {
                IconButton(name: .chat, label: "Chat") {}
                    .later(.chat)
                    .reads(.chat)
            }
            IconButton(
                name: isSideways ? .fullScreenExit : .fullScreen, label: isSideways ? "Exit full screen" : "Full screen"
            ) {
                turning.turn(to: isSideways ? .upright : .sideways)
            }
            .reads(.fullScreen)
        }
        // The pill is higher than the row. Without this the row would move when it comes and goes.
        .frame(height: 22)
    }

    private var liveGroup: some View {
        HStack(spacing: 12) {
            if snapshot.isLive {
                LiveDot(moving: true, side: 10)
            } else {
                Circle().fill(Tokens.dark.textQuiet).frame(width: 10, height: 10).accessibilityHidden(true)
            }
            if let startedAt = snapshot.channel.startedAt {
                RunningTime(
                    startedAt: startedAt, style: isSideways ? VideoText.wideTime : Tokens.Text.Phone.time,
                    isLive: snapshot.isLive
                )
                .foregroundStyle(Tokens.dark.onVideo)
                .reads(.time)
            }
            if snapshot.offersLive {
                BackToLive { watch.backToLive() }.reads(.backToLive)
            }
        }
        .padding(.leading, 5)
    }

    private var playPause: some View {
        let isPaused = snapshot.stage == .paused
        let side: CGFloat = isSideways ? 52.8 : 44
        let drawn = CGSize(width: side, height: side)
        return Button {
            watch.playPause()
        } label: {
            PlayPauseIcon(playing: !isPaused, size: side)
                .foregroundStyle(Tokens.dark.onVideo)
                .fingerSized(drawn: drawn)
        }
        .buttonStyle(PressStyle(kind: .button))
        .drawn(drawn)
        .accessibilityLabel(isPaused ? "Play" : "Pause")
        .reads(.middle)
    }
}

/// Text that only stands over a video.
enum VideoText {
    /// The running time, sideways.
    static let wideTime = TextToken(size: 15, weight: .medium, line: nil, tracking: 0)
    static let pill = TextToken(size: 14, weight: .semibold, line: nil, tracking: 0)
    /// The second line of a message.
    static let note = TextToken(size: 13, weight: .regular, line: nil, tracking: 0)
}

/// An icon to press, over a video.
struct IconButton: View {
    let name: IconName
    var side: CGFloat = 22
    let label: String
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        let drawn = CGSize(width: side, height: side)
        Button(action: action) {
            Icon(name: name, side: side).foregroundStyle(colors.onVideo).fingerSized(drawn: drawn)
        }
        .buttonStyle(PressStyle(kind: .button))
        .drawn(drawn)
        .accessibilityLabel(label)
    }
}

/// Goes to what is live now, from a pause or from behind.
private struct BackToLive: View {
    let action: () -> Void

    var body: some View {
        let drawn = CGSize(width: CGFloat.infinity, height: 28)
        Button(action: action) {
            HStack(spacing: 6) {
                Icon(name: .goLive, side: 16)
                Text("Back to live").textStyle(VideoText.pill).fixedSize()
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 12)
            .frame(minHeight: drawn.height)
            .background(.white.opacity(0.18), in: Capsule())
            .fingerSized(drawn: drawn)
        }
        .buttonStyle(PressStyle(kind: .button))
        .drawn(drawn)
    }
}

/// The channel's name and title, sideways, where there is no room under the video.
private struct ChannelOverVideo: View {
    let channel: WatchedChannel
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 8) {
                Text(channel.name).textStyle(Tokens.Text.Phone.name).foregroundStyle(colors.onVideo)
                PlatformBadge(service: channel.service, side: 15)
                LiveDot(moving: true)
                Text(channel.viewers)
                    .textStyle(Tokens.Text.Phone.number)
                    .foregroundStyle(colors.onVideoQuiet)
                    .fixedSize()
            }
            Text(channel.title).textStyle(Tokens.Text.Phone.detail).foregroundStyle(colors.onVideoQuiet)
        }
        .lineLimit(1)
        .frame(maxWidth: 380, alignment: .leading)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(channel.spoken)
        .reads(.channelOverVideo)
    }
}

/// Darkens the picture so that what lies over it can be read.
private struct VideoShade: View {
    let stage: WatchStage
    let isSideways: Bool

    var body: some View {
        ZStack(alignment: .top) {
            if isSideways {
                if stage.hasControls { along } else { Tokens.dark.background.opacity(stage.isOver ? 0.82 : 0.66) }
                if !stage.isOver { above.frame(height: 110) }
            } else {
                fade(from: 0.35, to: 0.6)
                LinearGradient(
                    stops: [.init(color: .black.opacity(0.72), location: 0), .init(color: .clear, location: 0.42)],
                    startPoint: .top, endPoint: .bottom
                )
                if !stage.hasControls { Tokens.dark.background.opacity(stage.isOver ? 0.9 : 0.72) }
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    /// Dark at the top and bottom, where the controls are.
    private var along: some View {
        LinearGradient(
            stops: [
                .init(color: .black.opacity(0.72), location: 0), .init(color: .black.opacity(0.12), location: 0.35),
                .init(color: .black.opacity(0.12), location: 0.62), .init(color: .black.opacity(0.72), location: 1),
            ],
            startPoint: .top, endPoint: .bottom
        )
    }

    /// Behind the name and title.
    private var above: some View {
        LinearGradient(
            stops: [
                .init(color: .black.opacity(0.88), location: 0), .init(color: .black.opacity(0.7), location: 0.45),
                .init(color: .clear, location: 1),
            ],
            startPoint: .top, endPoint: .bottom
        )
    }

    private func fade(from top: Double, to bottom: Double) -> some View {
        LinearGradient(colors: [.black.opacity(top), .black.opacity(bottom)], startPoint: .top, endPoint: .bottom)
    }
}
