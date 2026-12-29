import SwiftUI

/// The whole phone app: the lists, a stream over them, and the opening over everything.
struct PhoneRoot: View {
    let model: PhoneModel
    @Environment(\.scenePhase) private var phase
    /// The screen as it last stood upright.
    @State private var upright: PhoneSpace?

    var body: some View {
        GeometryReader { geometry in
            let space = PhoneSpace(geometry)
            // Behind a video that is sideways the lists stay laid out upright, and so keep their place.
            let lists = space.isSideways ? upright ?? space : space
            ZStack(alignment: .topLeading) {
                PhoneFrame(model: model)
                    .frame(width: lists.inner.width, height: lists.inner.height)
                    .opacity(model.watch.isOpen ? 0 : 1)
                    .allowsHitTesting(!model.watch.isOpen && !model.isOpening)
                over(space)
            }
            .onChange(of: space, initial: true) { old, now in
                if !now.isSideways { upright = now }
                if old.isSideways != now.isSideways { phoneMoved() }
            }
        }
        .task(id: model.followsList) {
            if model.followsList { await model.live.follow() }
        }
        .task(id: model.watch.isFollowed) {
            if model.watch.isFollowed { await model.watch.follow() }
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
            if let snapshot = model.watch.snapshot {
                WatchScreen(
                    watch: model.watch, snapshot: snapshot, turning: model.turning, screen: space.size,
                    insets: space.insets
                )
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
