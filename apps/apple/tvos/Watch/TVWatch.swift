import SwiftUI

/// One stream over the whole screen. `WatchRemote` says what is to have the focus and what a press does.
struct TVWatch: View {
    let watch: WatchModel
    let chat: TVChatModel
    let snapshot: WatchSnapshot
    @State private var remote: WatchRemote
    @FocusState private var focused: WatchSpot?
    @Environment(\.flight) private var flight

    static let margin = Tokens.Space.TV.contentStart.onTV
    static let size = CGSize(width: CGFloat(960).onTV, height: CGFloat(540).onTV)

    /// `remote` is for a page that starts with the focus somewhere else.
    init(watch: WatchModel, chat: TVChatModel, snapshot: WatchSnapshot, remote: WatchRemote? = nil) {
        self.watch = watch
        self.chat = chat
        self.snapshot = snapshot
        _remote = State(initialValue: remote ?? WatchRemote(watch: watch, chat: chat, snapshot: snapshot))
    }

    var body: some View {
        let focus = WatchFocus(remote: remote, state: $focused)
        ZStack(alignment: .topLeading) {
            WatchBackdrop(watch: watch, snapshot: remote.snapshot).opacity(flight == nil ? 1 : 0)
            WatchButton(spot: .picture, focus: focus) { Color.clear }
                .accessibilityLabel("Video")
                .accessibilityValue(remote.snapshot.stage == .starting ? "Loading" : "")
            Group {
                if remote.snapshot.stage.hasControls {
                    OverPicture(focus: focus, hasChat: showsChat)
                } else {
                    TVWatchMessage(focus: focus)
                }
            }
            .opacity(flight?.page ?? 1)
            // Over the shades, which would take its light away.
            if showsChat {
                TVChatBox(chat: chat.chat)
                    .opacity(remote.snapshot.isSwitching ? 0 : flight?.page ?? 1)
                    .transition(.opacity)
            }
        }
        .frame(width: Self.size.width, height: Self.size.height)
        .animation(ControlsFade.animation(showing: showsChat), value: showsChat)
        .onMoveCommand { _ in remote.moved() }
        .onPlayPauseCommand { remote.playPause() }
        .onExitCommand { remote.back() }
        .countsControlsTimeAnew(for: watch)
        .onChange(of: snapshot) { _, next in remote.show(next) }
        .onChange(of: focused) { _, spot in remote.reached(spot) }
        .task(id: remote.wish) { await follow(remote.wish) }
        .task(id: watch.isFollowed) {
            if watch.isFollowed { await watch.follow() }
        }
        .task(id: watch.isFollowed) {
            if watch.isFollowed { await chat.chat.followChoices() }
        }
        .task(id: followsChat) {
            if followsChat { await chat.chat.follow() }
        }
        .environment(\.colors, Tokens.dark)
    }

    /// A message of its own has the whole screen.
    private var showsChat: Bool { chat.isOn && !remote.snapshot.stage.isOver }
    private var followsChat: Bool { watch.isFollowed && chat.isOn }

    /// What is wished for may only be drawn, or let in, with the change that led to the wish. Until then the system
    /// refuses it without a word, so it is asked again.
    private func follow(_ wish: WatchSpot?) async {
        guard let wish else { return }
        while !Task.isCancelled {
            focused = wish
            try? await Task.sleep(for: .milliseconds(100))
        }
    }
}

/// What the views over a stream share about the focus.
struct WatchFocus {
    let remote: WatchRemote
    let state: FocusState<WatchSpot?>.Binding
}

/// Something over a stream that can have the focus and be pressed. As in the lists, it looks the way its label draws
/// it, without the system's own lift and shine.
struct WatchButton<Label: View>: View {
    let spot: WatchSpot
    let focus: WatchFocus
    @ViewBuilder let label: Label

    var body: some View {
        Button {
            focus.remote.press(spot)
        } label: {
            label
        }
        .buttonStyle(TVPressStyle())
        .focusEffectDisabled()
        .focused(focus.state, equals: spot)
        .disabled(!focus.remote.canFocus(spot))
        .contentShape(.accessibility, Rectangle())
        .accessibilityIdentifier(spot.identifier)
    }
}

/// The video, and what stands in for it: black until its first picture, and on that the preview the lists showed. The
/// preview is back for a stream that won't play or is over. While reconnecting the last picture stays.
private struct WatchBackdrop: View {
    let watch: WatchModel
    let snapshot: WatchSnapshot

    var body: some View {
        ZStack {
            Color.black
            PlayerSurface(player: watch.player)
            if !watch.hasPlayed { Color.black }
            if !watch.hasPlayed || snapshot.stage.isOver, let preview = snapshot.channel.preview {
                Picture(address: preview, channel: snapshot.channel.id, ground: .clear)
                    .aspectRatio(16 / 9, contentMode: .fit)
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// The controls or the other channels, which come and go together with who is on and the time.
private struct OverPicture: View {
    let focus: WatchFocus
    let hasChat: Bool

    private var snapshot: WatchSnapshot { focus.remote.snapshot }

    var body: some View {
        let isShown = snapshot.hasControlsUp || snapshot.isSwitching
        ZStack(alignment: .topLeading) {
            if snapshot.isBuffering {
                VideoSpinner().frame(width: TVWatch.size.width, height: TVWatch.size.height)
            }
            if isShown { everything.transition(.opacity) }
        }
        .animation(ControlsFade.animation(showing: isShown), value: isShown)
    }

    private var everything: some View {
        ZStack(alignment: .topLeading) {
            EdgeShades()
            TVWatchChannel(channel: snapshot.channel)
                .padding(.leading, TVWatch.margin)
                .padding(.top, CGFloat(30).onTV)
            // Chat is in its place.
            if !hasChat || snapshot.isSwitching {
                TVWatchTime(snapshot: snapshot)
                    .frame(width: TVWatch.size.width - TVWatch.margin, alignment: .trailing)
                    .padding(.top, CGFloat(30).onTV)
            }
            if snapshot.isSwitching {
                SwitchTiles(focus: focus)
            } else {
                TVControls(focus: focus)
            }
        }
    }
}

extension View {
    /// Lays a control on glass, or on white while it has the focus.
    func overVideo(in shape: some InsettableShape, isFocused: Bool) -> some View {
        modifier(OverVideo(shape: shape, isFocused: isFocused))
    }
}

private struct OverVideo<Outline: InsettableShape>: ViewModifier {
    let shape: Outline
    let isFocused: Bool
    @Environment(\.colors) private var colors

    func body(content: Content) -> some View {
        content
            .background {
                if isFocused {
                    shape.fill(colors.text)
                        .shadow(color: .black.opacity(0.45), radius: CGFloat(16).onTV, y: CGFloat(12).onTV)
                }
            }
            .lurkGlass(in: shape, over: .video)
    }
}

/// An arc in the middle of what it waits for.
struct VideoSpinner: View {
    var body: some View {
        Spinner(side: CGFloat(48).onTV, line: 2.2 * Geist.pointsPerUnit)
            .accessibilityElement()
            .accessibilityLabel("Loading")
    }
}

/// Makes what stands on the picture readable: darker towards every edge, with the middle left as it is.
/// Just dark enough for the texts to be read over a white picture.
private struct EdgeShades: View {
    private static let shade = Color(.sRGB, red: 5 / 255, green: 6 / 255, blue: 7 / 255)

    var body: some View {
        ZStack {
            fade([(0.86, 0), (0.785, 0.26), (0.65, 0.415), (0.45, 0.56), (0.2, 0.77), (0, 1)], from: .top, to: .bottom)
                .frame(maxHeight: .infinity, alignment: .top)
            fade([(0, 0), (0.12, 0.1), (0.38, 0.27), (0.572, 0.4), (0.71, 0.62), (0.9, 1)], from: .top, to: .bottom)
                .frame(maxHeight: .infinity, alignment: .bottom)
            HStack(spacing: 0) {
                side(from: .leading, to: .trailing)
                Spacer(minLength: 0)
                side(from: .trailing, to: .leading)
            }
        }
        .frame(width: TVWatch.size.width, height: TVWatch.size.height)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    private func side(from start: UnitPoint, to end: UnitPoint) -> some View {
        gradient([(0.5, 0), (0, 1)], from: start, to: end).frame(width: CGFloat(110).onTV)
    }

    private func fade(_ stops: [(Double, CGFloat)], from start: UnitPoint, to end: UnitPoint) -> some View {
        gradient(stops, from: start, to: end).frame(height: CGFloat(190).onTV)
    }

    /// As strong as given at each place.
    private func gradient(_ stops: [(Double, CGFloat)], from start: UnitPoint, to end: UnitPoint) -> LinearGradient {
        LinearGradient(
            stops: stops.map { .init(color: Self.shade.opacity($0.0), location: $0.1) }, startPoint: start,
            endPoint: end
        )
    }
}
