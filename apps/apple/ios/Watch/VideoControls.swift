import SwiftUI

/// The room that the controls of a video have.
struct VideoRoom: Equatable {
    let isSideways: Bool
    let insets: EdgeInsets
    let column: ChatColumn?
    /// What lies over the right of the picture beside chat.
    var covered: CGFloat = 0

    /// What the picture leaves free at the left.
    var margin: CGFloat { VideoPlace.margin(insets, beside: column) }
    /// What of the picture chat lies on.
    var underChat: CGFloat { column.map { $0.isOver ? $0.width : 0 } ?? 0 }

    var leading: CGFloat { isSideways ? max(insets.leading, insets.trailing, column == nil ? 24 : 18) - 10 : 14 }

    var trailing: CGFloat {
        guard isSideways else { return 14 }
        return column == nil ? max(insets.leading, insets.trailing, 22) - 8 : 16 + covered
    }

    /// What is in the middle stands in the middle of what can be seen.
    var middle: CGFloat { column == nil ? 0 : insets.leading }
}

/// Everything over the picture while the controls are up, and the message there when it doesn't play.
struct VideoControls: View {
    let watch: WatchModel
    let chat: ChatModel
    let snapshot: WatchSnapshot
    let turning: Turning
    let room: VideoRoom
    @Environment(\.flight) private var flight

    var body: some View {
        ZStack {
            if flight == nil { VideoShade(stage: snapshot.stage, isSideways: isSideways) }
            VStack(spacing: 0) {
                top
                Spacer(minLength: 0)
                if isSideways || snapshot.stage.hasControls { bottom }
            }
            .padding(.leading, room.leading)
            .padding(.trailing, room.trailing)
            .padding(.top, isSideways ? 13 : 12)
            .padding(.bottom, isSideways ? 18 : 12)
            Group {
                if snapshot.stage.hasControls {
                    playPause
                } else {
                    VideoMessage(watch: watch, snapshot: snapshot, gap: isSideways ? 20 : 16)
                }
            }
            .padding(.leading, room.middle)
        }
    }

    private var isSideways: Bool { room.isSideways }

    private var side: CGFloat { isSideways ? 44 : 40 }

    private var top: some View {
        HStack(alignment: .top, spacing: 26) {
            HStack(alignment: .top, spacing: 6) {
                GlassButton(name: .down, icon: isSideways ? 23 : 22, side: side, label: "Close stream") {
                    watch.close()
                }
                .reads(.close)
                if isSideways { ChannelOverVideo(channel: snapshot.channel).padding(.top, 1) }
            }
            Spacer(minLength: 0)
            tools
        }
    }

    /// Two buttons on one pill. The pill stays as it is while they are dimmed.
    private var tools: some View {
        let icon: CGFloat = isSideways ? 22 : 21
        let size = CGSize(width: isSideways ? 50 : 46, height: side)
        let inner: CGFloat = isSideways ? 10 : 7
        return HStack(spacing: 0) {
            VideoButton(size: size, label: "Picture in picture") {
            } content: {
                Icon(name: .pip, side: icon).padding(.leading, inner)
            }
            .later(.pip)
            .reads(.pip)
            VideoButton(size: size, label: "Player settings") {
            } content: {
                Icon(name: .sliders, side: icon).padding(.trailing, inner)
            }
            .later(.playerMenu)
            .reads(.settings)
        }
        .lurkGlass(in: Capsule(), over: .video)
    }

    private var bottom: some View {
        HStack(alignment: .bottom, spacing: 8) {
            if !snapshot.stage.isOver, snapshot.stage != .starting {
                liveGroup
                    .padding(.leading, isSideways ? 4 : 0)
                    .padding(.bottom, isSideways ? 6 : 2)
            }
            Spacer(minLength: 0)
            if isSideways { chatButton }
            GlassButton(
                name: isSideways ? .fullScreenExit : .fullScreen, icon: isSideways ? 21 : 20, side: side,
                label: isSideways ? "Exit full screen" : "Full screen"
            ) {
                turning.turn(to: isSideways ? .upright : .sideways)
            }
            .reads(.fullScreen)
        }
    }

    /// Takes chat from beside the picture to over it, then away, then back.
    private var chatButton: some View {
        let (next, label): (ChatChoices.Sideways, String) =
            switch chat.choices.sideways {
            case .beside: (.over, "Chat over the video")
            case .over: (.hidden, "Hide chat")
            case .hidden: (.beside, "Show chat")
            }
        return GlassButton(name: .chat, icon: 21, side: side, label: label) { chat.choose(.sideways(next)) }
            .reads(.chatButton)
    }

    private var liveGroup: some View {
        HStack(spacing: 8) {
            HStack(spacing: 8) {
                if snapshot.isLive {
                    LiveDot(moving: true, side: 8)
                } else {
                    Circle().fill(Tokens.dark.textQuiet).frame(width: 8, height: 8).accessibilityHidden(true)
                }
                if let startedAt = snapshot.channel.startedAt {
                    RunningTime(startedAt: startedAt, style: Tokens.Text.Phone.time, isLive: snapshot.isLive)
                        .foregroundStyle(Tokens.dark.onVideo)
                        .fixedSize()
                        .reads(.time)
                }
            }
            .padding(.horizontal, 13)
            .frame(height: VideoText.pillHeight)
            .lurkGlass(in: Capsule(), over: .video)
            if snapshot.offersLive {
                BackToLive { watch.backToLive() }.reads(.backToLive)
            }
        }
    }

    private var playPause: some View {
        let isPaused = snapshot.stage == .paused
        let side: CGFloat = isSideways ? 76 : 64
        return Button {
            watch.playPause()
        } label: {
            PlayPauseIcon(playing: !isPaused, size: isSideways ? 52.8 : 44)
                .foregroundStyle(Tokens.dark.onVideo)
                .frame(width: side, height: side)
                .lurkGlass(in: Circle(), over: .video)
                .contentShape(Circle())
        }
        .buttonStyle(PressStyle(kind: .button))
        .accessibilityLabel(isPaused ? "Play" : "Pause")
        .reads(.middle)
    }
}

/// Text that only stands over a video.
enum VideoText {
    static let pillHeight: CGFloat = 32
    static let pill = TextToken(size: 13, weight: .semibold, line: nil, tracking: 0)
    /// The second line of a message.
    static let note = TextToken(size: 13, weight: .regular, line: nil, tracking: 0)
}

/// Something to press over a video, drawn at `size`. A finger may land on more than that.
private struct VideoButton<Content: View>: View {
    let size: CGSize
    let label: String
    let action: () -> Void
    @ViewBuilder let content: Content

    var body: some View {
        Button(action: action) {
            content
                .foregroundStyle(Tokens.dark.onVideo)
                .frame(width: size.width, height: size.height)
                .fingerSized(drawn: size)
        }
        .buttonStyle(PressStyle(kind: .button))
        .drawn(size)
        .accessibilityLabel(label)
    }
}

/// An icon on a round glass of its own.
private struct GlassButton: View {
    let name: IconName
    let icon: CGFloat
    let side: CGFloat
    let label: String
    let action: () -> Void

    var body: some View {
        let size = CGSize(width: side, height: side)
        VideoButton(size: size, label: label, action: action) {
            Icon(name: name, side: icon)
                .frame(width: side, height: side)
                .lurkGlass(in: Circle(), over: .video)
        }
    }
}

/// Goes to what is live now, from a pause or from behind.
private struct BackToLive: View {
    let action: () -> Void

    var body: some View {
        let drawn = CGSize(width: CGFloat.infinity, height: VideoText.pillHeight)
        Button(action: action) {
            HStack(spacing: 6) {
                Icon(name: .goLive, side: 15)
                Text("Back to live").textStyle(VideoText.pill).fixedSize()
            }
            .foregroundStyle(Tokens.dark.onVideo)
            .padding(.horizontal, 15)
            .frame(height: drawn.height)
            .lurkGlass(in: Capsule(), over: .video)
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
                PlatformLogo(service: channel.service, ground: .black)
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
struct VideoShade: View {
    let stage: WatchStage
    let isSideways: Bool

    var body: some View {
        ZStack(alignment: .top) {
            if isSideways {
                if stage.hasControls { along } else { Tokens.dark.background.opacity(stage.isOver ? 0.82 : 0.66) }
                if !stage.isOver { above.frame(height: 110) }
            } else {
                Color.black.opacity(0.38)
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
}
