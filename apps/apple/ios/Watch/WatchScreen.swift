import SwiftUI

/// A stream: the video with its controls, and the channel under it. Sideways the video has the whole screen. It is one
/// layout for both, so the picture stays where it is in the page and plays on while the phone turns.
struct WatchScreen: View {
    let watch: WatchModel
    let chat: ChatModel
    let snapshot: WatchSnapshot
    let turning: Turning
    /// The whole screen, with what the insets take of it.
    let screen: CGSize
    let insets: EdgeInsets
    @Environment(\.colors) private var colors
    @Environment(\.flight) private var flight

    var body: some View {
        ZStack(alignment: .top) {
            (isSideways ? Color.black : colors.background).opacity(flight == nil ? 1 : 0)
            VideoArea(watch: watch, snapshot: snapshot, turning: turning, isSideways: isSideways, insets: insets)
                .frame(width: video.width, height: video.height)
                .padding(.top, video.minY)
            if !isSideways {
                VStack(spacing: 0) {
                    ChannelBar(channel: snapshot.channel, isOver: snapshot.stage.isOver)
                    ChatPage(chat: chat, bottom: insets.bottom).id(snapshot.channel.id)
                }
                .padding(.top, video.maxY)
                .opacity(flight?.page ?? 1)
            }
        }
        .frame(width: screen.width, height: screen.height)
        .accessibilityElement(children: .contain)
        .accessibilityAction(.escape) { watch.close() }
        .countsControlsTimeAnew(for: watch)
        .onAppear { UIDevice.current.beginGeneratingDeviceOrientationNotifications() }
        .onDisappear { UIDevice.current.endGeneratingDeviceOrientationNotifications() }
    }

    private var isSideways: Bool { screen.width > screen.height }
    private var video: CGRect { VideoPlace.frame(on: screen, insets: insets) }
}

extension WatchSnapshot {
    /// Whether something lies on the picture.
    var showsControls: Bool { stage != .playing || hasControlsUp }
}

/// Where a stream has its video: under what the device keeps at the top, or on the whole screen when that is sideways.
enum VideoPlace {
    static func frame(on screen: CGSize, insets: EdgeInsets) -> CGRect {
        guard screen.width < screen.height else { return CGRect(origin: .zero, size: screen) }
        return CGRect(
            x: 0, y: PhoneEdges(insets).top, width: screen.width, height: (screen.width * 9 / 16).rounded()
        )
    }

    /// The part of it that a preview fills. Sideways the screen is wider than any picture.
    static func preview(on screen: CGSize, insets: EdgeInsets) -> CGRect {
        let video = frame(on: screen, insets: insets)
        let width = min(video.width, video.height * 16 / 9)
        return CGRect(x: video.midX - width / 2, y: video.minY, width: width, height: video.height)
    }
}

/// The picture and everything that lies over it. Always in the dark colours, because a video is no lighter by day.
private struct VideoArea: View {
    let watch: WatchModel
    let snapshot: WatchSnapshot
    let turning: Turning
    let isSideways: Bool
    let insets: EdgeInsets
    @Environment(\.flight) private var flight
    @Environment(\.holdsStill) private var holdsStill

    var body: some View {
        ZStack {
            picture.opacity(flight == nil ? 1 : 0)
            touch
            Group {
                if snapshot.showsControls {
                    VideoControls(
                        watch: watch, snapshot: snapshot, turning: turning, isSideways: isSideways, insets: insets
                    )
                    .transition(.opacity)
                } else if snapshot.isBuffering {
                    Spinner(side: 34, line: 2.2).allowsHitTesting(false).accessibilityHidden(true)
                }
            }
            .opacity(flight?.page ?? 1)
        }
        .animation(
            holdsStill ? nil : ControlsFade.animation(showing: snapshot.showsControls), value: snapshot.showsControls
        )
        .simultaneousGesture(
            DragGesture().onEnded { if SwipeDown.leaves($0.translation) { watch.close() } }
        )
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .environment(\.colors, Tokens.dark)
    }

    /// The preview stays until the video has a picture of its own.
    private var picture: some View {
        ZStack {
            // On the way back the preview has it.
            if flight?.isLeaving != true { PlayerSurface(player: watch.player).accessibilityHidden(true) }
            if !watch.hasPlayed || snapshot.stage.isOver {
                Picture(address: snapshot.channel.preview, channel: snapshot.channel.id)
                    .aspectRatio(16 / 9, contentMode: .fit)
                    .allowsHitTesting(false)
            }
        }
    }

    /// Takes the taps that no control does.
    private var touch: some View {
        Color.clear
            .contentShape(Rectangle())
            .onTapGesture { watch.tap() }
            .accessibilityElement()
            .accessibilityLabel("Video")
            .accessibilityHint(hint)
            .accessibilityAction { watch.tap() }
            .reads(.video)
    }

    private var hint: String {
        guard snapshot.stage == .playing else { return "" }
        return snapshot.hasControlsUp ? "Hides the controls" : "Shows the controls"
    }
}

/// Swiping the video down leaves the stream, the same as the arrow.
enum SwipeDown {
    private static let distance: CGFloat = 40

    static func leaves(_ way: CGSize) -> Bool {
        way.height > distance && way.height > abs(way.width)
    }
}

/// The order in which VoiceOver goes through the page. On screen the controls lie over the video, so their places say
/// nothing about it.
enum ReadingOrder: Int {
    case video, close, channelOverVideo, pip, settings, middle, action, time, backToLive, fullScreen, channel, follow
    case notices, chat, newMessages, composer
}

extension View {
    func reads(_ place: ReadingOrder) -> some View {
        accessibilitySortPriority(-Double(place.rawValue))
    }
}
