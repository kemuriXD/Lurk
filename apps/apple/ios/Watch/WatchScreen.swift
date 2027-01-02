import SwiftUI

/// A stream: the video with its controls, and the channel and its chat under it. Sideways the video has the whole
/// screen, with chat beside or over it. It is one layout for both, so the picture stays where it is in the page and
/// plays on while the phone turns.
struct WatchScreen: View {
    let watch: WatchModel
    let chat: ChatModel
    let snapshot: WatchSnapshot
    let turning: Turning
    /// The whole screen, with what the insets take of it.
    let screen: CGSize
    let insets: EdgeInsets
    /// The width of chat since its edge was taken, until the core has it.
    @State private var dragged: CGFloat?
    @Environment(\.colors) private var colors
    @Environment(\.flight) private var flight

    var body: some View {
        let column = column
        let video = VideoPlace.frame(on: screen, insets: insets, beside: column)
        ZStack(alignment: .topLeading) {
            (isSideways ? Color.black : colors.background).opacity(flight == nil ? 1 : 0)
            VideoArea(
                watch: watch, chat: chat, snapshot: snapshot, turning: turning,
                room: VideoRoom(isSideways: isSideways, insets: insets, column: column, covered: covered(column))
            )
            .frame(width: video.width, height: video.height)
            .padding(.top, video.minY)
            if !isSideways || column != nil { page(column, under: video) }
            if let column {
                if chat.panels.pages.isEmpty { edge(column) } else { panel(column) }
            }
        }
        .frame(width: screen.width, height: screen.height)
        .chatSheet(chat, snapshot.channel, isUpright: !isSideways)
        .onChange(of: chat.choices.sidewaysWidth) { dragged = nil }
        // Nothing is open over a chat that isn't there.
        .onChange(of: isSideways && column == nil) { _, isGone in if isGone { chat.panels.close() } }
        .accessibilityElement(children: .contain)
        .accessibilityAction(.escape) { if chat.panels.pages.isEmpty { watch.close() } else { chat.panels.back() } }
        .countsControlsTimeAnew(for: watch)
        .onAppear { UIDevice.current.beginGeneratingDeviceOrientationNotifications() }
        .onDisappear { UIDevice.current.endGeneratingDeviceOrientationNotifications() }
    }

    private func page(_ column: ChatColumn?, under video: CGRect) -> some View {
        VStack(spacing: 0) {
            if !isSideways {
                ChannelBar(channel: snapshot.channel, isOver: snapshot.stage.isOver)
            }
            ChatPage(
                chat: chat, room: room(column),
                cover: isSideways ? nil : ChatSheetHeight.top(chat.panels, snapshot.channel, on: screen.height)
            )
            .id(snapshot.channel.id)
        }
        .background { if let column { ground(column) } }
        .frame(width: column?.width)
        .padding(.top, isSideways ? 0 : video.maxY)
        .padding(.leading, column.map { screen.width - $0.width } ?? 0)
        .overVideo(column?.isOver == true)
        .opacity(flight?.page ?? 1)
        // A page over it hides it from VoiceOver too, unless it is beside it.
        .accessibilityHidden(
            true, isEnabled: isSideways && !chat.panels.pages.isEmpty && !ChatPanelColumn.isLeft(chat.panels, column))
    }

    private func edge(_ column: ChatColumn) -> some View {
        ChatEdge(column: column, screen: screen) {
            dragged = $0
        } chosen: {
            dragged = $0
            chat.choose(.sidewaysWidth(Int($0.rounded())))
        }
        .offset(x: screen.width - column.width - 16)
        .opacity(flight?.page ?? 1)
    }

    private func panel(_ column: ChatColumn) -> some View {
        ZStack(alignment: .topLeading) {
            Color.black.opacity(0.2).allowsHitTesting(false)
            ChatPanelColumn(
                chat: chat, channel: snapshot.channel, column: column, screen: screen, insets: insets,
                cameraIsRight: turning.cameraIsRight)
        }
        .overVideo(column.isOver)
        .opacity(flight?.page ?? 1)
    }

    /// What a page that is wider than chat takes of the picture.
    private func covered(_ column: ChatColumn?) -> CGFloat {
        guard let column, !chat.panels.pages.isEmpty else { return 0 }
        return ChatPanelColumn.width(column) - column.width
    }

    private var isSideways: Bool { screen.width > screen.height }

    private var column: ChatColumn? {
        var column = ChatColumn(chat.choices, on: screen)
        if let dragged { column?.width = dragged }
        return column
    }

    private func room(_ column: ChatColumn?) -> ChatRoom {
        guard let column else { return .under(bottom: insets.bottom) }
        guard column.isOver else { return .beside(insets, cameraIsRight: turning.cameraIsRight) }
        return .over(insets, cameraIsRight: turning.cameraIsRight, hasControls: snapshot.showsControls)
    }

    @ViewBuilder private func ground(_ column: ChatColumn) -> some View {
        if column.isOver {
            Tokens.dark.background.opacity(chat.ground.strength)
        } else {
            colors.background
        }
    }
}

extension View {
    /// A video is no lighter by day, and neither is what lies over it.
    fileprivate func overVideo(_ isOver: Bool) -> some View {
        transformEnvironment(\.colors) { if isOver { $0 = Tokens.dark } }
            .transformEnvironment(\.colorScheme) { if isOver { $0 = .dark } }
    }
}

extension WatchSnapshot {
    /// Whether something lies on the picture.
    var showsControls: Bool { stage != .playing || hasControlsUp }
}

/// The picture and everything that lies over it. Always in the dark colours, because a video is no lighter by day.
private struct VideoArea: View {
    let watch: WatchModel
    let chat: ChatModel
    let snapshot: WatchSnapshot
    let turning: Turning
    let room: VideoRoom
    /// A tap was a moment ago, and another one now means chat.
    @State private var awaitsSecond = false
    @Environment(\.flight) private var flight
    @Environment(\.holdsStill) private var holdsStill

    var body: some View {
        ZStack {
            picture.opacity(flight == nil ? 1 : 0)
            touch
            Group {
                if snapshot.showsControls, !ChatPanelColumn.isLeft(chat.panels, room.column) {
                    VideoControls(
                        watch: watch, chat: chat, snapshot: snapshot, turning: turning, room: room
                    )
                    // The second of two taps isn't for the button that the first one has brought.
                    .allowsHitTesting(!awaitsSecond)
                    .transition(.opacity)
                } else if snapshot.isBuffering {
                    Spinner(side: 34, line: 2.2).allowsHitTesting(false).accessibilityHidden(true)
                        .padding(.leading, room.margin)
                }
            }
            .padding(.trailing, room.underChat)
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
        .padding(.leading, room.margin)
    }

    /// Takes the taps that no control does.
    private var touch: some View {
        Color.clear
            .contentShape(Rectangle())
            .onTapGesture(perform: tap)
            .accessibilityElement()
            .accessibilityLabel("Video")
            .accessibilityHint(hint)
            .accessibilityAction { watch.tap() }
            .reads(.video)
    }

    /// The controls don't wait for a second tap. Two of them leave the controls as they were, and hide chat or bring it
    /// back.
    private func tap() {
        watch.tap()
        guard room.isSideways else { return }
        if awaitsSecond { chat.toggleSideways() }
        awaitsSecond.toggle()
        guard awaitsSecond else { return }
        Task {
            try? await Task.sleep(for: .milliseconds(300))
            awaitsSecond = false
        }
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
    case video, close, channelOverVideo, pip, settings, middle, action, time, backToLive, chatButton
    case fullScreen, channel, follow, notices, chat, newMessages, composer, chatWidth
}

extension View {
    func reads(_ place: ReadingOrder) -> some View {
        accessibilitySortPriority(-Double(place.rawValue))
    }
}
