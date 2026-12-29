import SwiftUI

/// The whole phone app: the lists, a stream over them, and the opening over everything.
struct PhoneRoot: View {
    let model: PhoneModel
    @Environment(\.scenePhase) private var phase
    @Environment(\.screenInsets) private var given
    /// The screen as it last stood upright.
    @State private var upright: PhoneSpace?

    var body: some View {
        GeometryReader { geometry in
            let space = PhoneSpace(geometry, insets: given)
            // Behind a video that is sideways the lists stay laid out upright, and so keep their place.
            let lists = space.isSideways ? upright ?? space : space
            ZStack(alignment: .topLeading) {
                PhoneFrame(model: model, edges: PhoneEdges(lists.insets))
                    .frame(width: lists.size.width, height: lists.size.height)
                    .opacity(model.watch.isOpen ? 0 : 1)
                    .allowsHitTesting(!model.watch.isOpen && !model.isOpening)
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

    private func phoneMoved() {
        model.turning.isHeld(Way(UIDevice.current.orientation))
    }
}

/// The whole screen, and what the device takes of it at each side.
private struct PhoneSpace: Equatable {
    let size: CGSize
    let insets: EdgeInsets

    init(_ geometry: GeometryProxy, insets given: EdgeInsets?) {
        let taken = geometry.safeAreaInsets
        size = CGSize(
            width: geometry.size.width + taken.leading + taken.trailing,
            height: geometry.size.height + taken.top + taken.bottom
        )
        insets = given ?? taken
    }

    var isSideways: Bool { size.width > size.height }
}

/// The pages, with the bar over their lower end and the filter's sheet over everything.
struct PhoneFrame: View {
    @Bindable var model: PhoneModel
    let edges: PhoneEdges
    @Environment(\.colors) private var colors

    var body: some View {
        ZStack(alignment: .bottom) {
            colors.background
            LiveScreen(model: model.live, edges: edges)
                .shown(model.tab == .browse, isRead: isRead)
            FollowingScreen(edges: edges) { model.tab = .browse }
                .shown(model.tab == .following, isRead: isRead)
            BottomBar(tab: $model.tab, filter: filterButton, bottom: edges.bottom) {
                model.live.isChoosingFilter = true
            }
            .accessibilityHidden(!isRead || model.live.isChoosingFilter)
            FilterSheetLayer(model: model.live)
        }
    }

    /// Whether VoiceOver finds the lists at all.
    private var isRead: Bool { !model.isOpening && !model.watch.isOpen }

    /// The filter stands on Browse, unless there is nothing to choose between.
    private var filterButton: ChannelFilter? {
        model.tab == .browse && model.live.snapshot.page.canBeFiltered ? model.live.snapshot.filter : nil
    }
}

extension View {
    /// Keeps a page that isn't seen as it was left, out of reach. VoiceOver is told once for each page: a "not hidden"
    /// from further out would bring back what is hidden further in.
    fileprivate func shown(_ isShown: Bool, isRead: Bool) -> some View {
        opacity(isShown ? 1 : 0)
            .allowsHitTesting(isShown)
            .accessibilityHidden(!isShown || !isRead)
    }
}
