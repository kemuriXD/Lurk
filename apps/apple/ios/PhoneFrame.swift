import SwiftUI

/// The whole phone app: the lists, a stream over them, and the opening over everything.
struct PhoneRoot: View {
    let model: PhoneModel
    @Environment(\.scenePhase) private var phase
    @Environment(\.colors) private var colors

    var body: some View {
        GeometryReader { geometry in
            let space = PhoneSpace(geometry)
            ZStack(alignment: .topLeading) {
                // What the lists fade into, and out of.
                colors.background.ignoresSafeArea()
                // Behind a video that is sideways too, and so the lists keep their place.
                StaysUpright { PhoneFrame(model: model) }
                    .frame(width: space.size.width, height: space.size.height)
                    .ignoresSafeArea()
                    .fades(behind: model.flight)
                    .allowsHitTesting(!model.watch.isOpen && !model.isOpening)
                over(space)
            }
            .onChange(of: space, initial: true) { old, now in
                model.isSideways = now.isSideways
                if old.isSideways != now.isSideways { phoneMoved() }
            }
        }
        .environment(\.places, model.places)
        .onChange(of: model.live.snapshot.rows.map(\.id)) {
            Task {
                // Until the rows are laid out, and what is being read is back in its place.
                try? await Task.sleep(for: .milliseconds(60))
                model.listMoved()
            }
        }
        .task(id: model.followsList) {
            if model.followsList { await model.live.follow() }
        }
        .task(id: model.watch.isFollowed) {
            if model.watch.isFollowed { await model.watch.follow() }
        }
        .task(id: model.watch.isFollowed) {
            if model.watch.isFollowed { await model.chat.followChoices() }
        }
        .task(id: model.followsChat) {
            if model.followsChat { await model.chat.follow() }
        }
        .onChange(of: phase) { _, now in
            if now == .background { model.wentAway() }
            if now == .active { model.cameBack() }
        }
        .onChange(of: model.orientations) { _, ways in model.onTurn(ways) }
        .onReceive(NotificationCenter.default.publisher(for: UIDevice.orientationDidChangeNotification)) { _ in
            phoneMoved()
        }
    }

    /// What lies over the lists, on the whole screen.
    private func over(_ space: PhoneSpace) -> some View {
        ZStack(alignment: .topLeading) {
            FlightLayer(
                flight: model.flight,
                video: VideoPlace.preview(
                    on: space.size, insets: space.insets, beside: ChatColumn(model.chat.choices, on: space.size)),
                corner: Tokens.Space.Phone.pictureCorner
            ) {
                if let snapshot = model.shown {
                    WatchScreen(
                        watch: model.watch, chat: model.chat, snapshot: snapshot, turning: model.turning,
                        screen: space.size, insets: space.insets
                    )
                    .allowsHitTesting(model.watch.isOpen)
                    .accessibilityHidden(true, isEnabled: !model.watch.isOpen)
                }
            } shade: {
                if let snapshot = model.shown, snapshot.showsControls {
                    VideoShade(stage: snapshot.stage, isSideways: space.isSideways)
                }
            }
            if model.isOpening {
                Opening { model.openingEnded() }
            }
        }
        .frame(width: space.size.width, height: space.size.height, alignment: .topLeading)
        .ignoresSafeArea()
    }

    private func phoneMoved() {
        model.turning.isHeld(Way(UIDevice.current.orientation))
        Task {
            // The screen follows the phone a moment later, and from one side to the other it keeps its size.
            for _ in 0..<2 {
                let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
                let isRight = scene?.effectiveGeometry.interfaceOrientation == .landscapeLeft
                if isRight != model.turning.cameraIsRight { model.turning.cameraIsRight = isRight }
                try? await Task.sleep(for: .milliseconds(600))
            }
        }
    }
}

/// The whole screen, and what the device takes of it at each side.
private struct PhoneSpace: Equatable {
    /// Without what the device takes.
    let inner: CGSize
    let insets: EdgeInsets

    init(_ geometry: GeometryProxy) {
        inner = geometry.size
        insets = geometry.safeAreaInsets
    }

    var size: CGSize {
        CGSize(width: inner.width + insets.leading + insets.trailing, height: inner.height + insets.top + insets.bottom)
    }

    var isSideways: Bool { size.width > size.height }
}

/// The pages, on the ground that they share.
struct PhoneFrame: View {
    let model: PhoneModel
    @Environment(\.colors) private var colors

    var body: some View {
        PhoneTabs(model: model)
            .background { colors.background.ignoresSafeArea() }
            // Nothing of it is read while something lies over it. Only said then: a "not hidden" from here would bring
            // back the page that is hidden further in.
            .accessibilityHidden(true, isEnabled: model.isOpening || model.watch.isOpen)
    }
}
