import SwiftUI

/// One stream over the whole screen. `WatchRemote` says what is to have the focus and what a press does.
struct TVWatch: View {
    let watch: WatchModel
    let snapshot: WatchSnapshot
    @State private var remote: WatchRemote
    @FocusState private var focused: WatchSpot?
    @Environment(\.flight) private var flight

    static let margin = CGFloat(48).onTV
    static let size = CGSize(width: CGFloat(960).onTV, height: CGFloat(540).onTV)

    /// `remote` is for a page that starts with the focus somewhere else.
    init(watch: WatchModel, snapshot: WatchSnapshot, remote: WatchRemote? = nil) {
        self.watch = watch
        self.snapshot = snapshot
        _remote = State(initialValue: remote ?? WatchRemote(watch: watch, snapshot: snapshot))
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
                    OverPicture(focus: focus)
                } else {
                    TVWatchMessage(focus: focus)
                }
            }
            .opacity(flight?.page ?? 1)
        }
        .frame(width: Self.size.width, height: Self.size.height)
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
        .environment(\.colors, Tokens.dark)
    }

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

    private var snapshot: WatchSnapshot { focus.remote.snapshot }

    var body: some View {
        let isShown = snapshot.hasControlsUp || snapshot.isSwitching
        ZStack(alignment: .topLeading) {
            if snapshot.isBuffering {
                VideoSpinner().frame(width: TVWatch.size.width, height: TVWatch.size.height)
            }
            if isShown { everything.transition(.opacity) }
        }
        .animation(.easeOut(duration: 0.15), value: isShown)
    }

    private var everything: some View {
        ZStack(alignment: .topLeading) {
            EdgeShades()
            TVWatchChannel(channel: snapshot.channel)
                .padding(.leading, TVWatch.margin)
                .padding(.top, CGFloat(30).onTV)
            TVWatchTime(snapshot: snapshot)
                .frame(width: TVWatch.size.width - TVWatch.margin, alignment: .trailing)
                .padding(.top, CGFloat(44).onTV)
            if snapshot.isSwitching {
                SwitchTiles(focus: focus)
            } else {
                TVControls(focus: focus)
            }
        }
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
private struct EdgeShades: View {
    private static let shade = Color(.sRGB, red: 5 / 255, green: 6 / 255, blue: 7 / 255)

    var body: some View {
        ZStack {
            fade([(0.86, 0), (0.55, 0.4), (0, 1)], from: .top, to: .bottom)
                .frame(maxHeight: .infinity, alignment: .top)
            fade([(0, 0), (0.6, 0.6), (0.9, 1)], from: .top, to: .bottom)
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
