import SwiftUI

/// A stream: the video with its controls, and the channel under it. Sideways the video has the whole screen. It is one
/// layout for both, so the picture stays where it is in the page and plays on while the phone turns.
struct WatchScreen: View {
    let watch: WatchModel
    let snapshot: WatchSnapshot
    let turning: Turning
    /// The whole screen, with what the insets take of it.
    let screen: CGSize
    let insets: EdgeInsets
    @Environment(\.colors) private var colors

    var body: some View {
        ZStack(alignment: .top) {
            isSideways ? Color.black : colors.background
            VideoArea(watch: watch, snapshot: snapshot, turning: turning, isSideways: isSideways, insets: insets)
                .frame(width: screen.width, height: videoHeight)
                .padding(.top, videoTop)
            if !isSideways {
                ChannelBar(channel: snapshot.channel, isOver: snapshot.stage.isOver)
                    .padding(.top, videoTop + videoHeight)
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
    private var videoTop: CGFloat { isSideways ? 0 : PhoneEdges(insets).top }
    private var videoHeight: CGFloat { isSideways ? screen.height : (screen.width * 9 / 16).rounded() }
}

/// The picture and everything that lies over it. Always in the dark colours, because a video is no lighter by day.
private struct VideoArea: View {
    let watch: WatchModel
    let snapshot: WatchSnapshot
    let turning: Turning
    let isSideways: Bool
    let insets: EdgeInsets

    var body: some View {
        ZStack {
            PlayerSurface(player: watch.player).accessibilityHidden(true)
            if !watch.hasPlayed || snapshot.stage.isOver {
                Picture(address: snapshot.channel.preview, channel: snapshot.channel.id)
                    .aspectRatio(16 / 9, contentMode: .fit)
                    .allowsHitTesting(false)
            }
            touch
            if showsControls {
                VideoControls(
                    watch: watch, snapshot: snapshot, turning: turning, isSideways: isSideways, insets: insets
                )
                .transition(.opacity)
            } else if snapshot.isBuffering {
                Spinner(side: 34, line: 2.2).allowsHitTesting(false).accessibilityHidden(true)
            }
        }
        .animation(ControlsFade.animation(showing: showsControls), value: showsControls)
        .simultaneousGesture(
            DragGesture().onEnded { if SwipeDown.leaves($0.translation) { watch.close() } }
        )
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .environment(\.colors, Tokens.dark)
    }

    private var showsControls: Bool { snapshot.stage != .playing || snapshot.hasControlsUp }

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
    case video, close, channelOverVideo, pip, settings, middle, action, time, backToLive, chat, fullScreen, channel
    case follow
}

extension View {
    func reads(_ place: ReadingOrder) -> some View {
        accessibilitySortPriority(-Double(place.rawValue))
    }
}
