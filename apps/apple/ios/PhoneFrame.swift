import SwiftUI

/// The whole phone app: the frame, and the opening over it.
struct PhoneRoot: View {
    let model: PhoneModel
    @Environment(\.scenePhase) private var phase

    var body: some View {
        ZStack {
            PhoneFrame(model: model)
                .accessibilityHidden(model.isOpening)
            if model.isOpening {
                Opening { model.openingEnded() }
            }
        }
        .task(id: model.followsList) {
            if model.followsList { await model.live.follow() }
        }
        .onChange(of: phase) { _, now in
            if now == .background { model.wentAway() }
            if now == .active { model.cameBack() }
        }
    }
}

/// The pages, with the bar over their lower end and the filter's sheet over everything.
struct PhoneFrame: View {
    @Bindable var model: PhoneModel
    @Environment(\.colors) private var colors
    @Environment(\.screenInsets) private var given

    var body: some View {
        GeometryReader { space in
            let edges = PhoneEdges(given ?? space.safeAreaInsets)
            ZStack(alignment: .bottom) {
                colors.background
                LiveScreen(model: model.live, edges: edges)
                    .shown(model.tab == .browse)
                FollowingScreen(edges: edges) { model.tab = .browse }
                    .shown(model.tab == .following)
                BottomBar(tab: $model.tab, filter: filterButton, bottom: edges.bottom) {
                    model.live.isChoosingFilter = true
                }
                .accessibilityHidden(model.live.isChoosingFilter)
                FilterSheetLayer(model: model.live)
            }
            .ignoresSafeArea()
        }
    }

    /// The filter stands on Browse, unless there is nothing to choose between.
    private var filterButton: ChannelFilter? {
        model.tab == .browse && model.live.snapshot.page.canBeFiltered ? model.live.snapshot.filter : nil
    }
}

extension View {
    /// Keeps a page that isn't seen as it was left, out of reach.
    fileprivate func shown(_ isShown: Bool) -> some View {
        opacity(isShown ? 1 : 0)
            .allowsHitTesting(isShown)
            .accessibilityHidden(!isShown)
    }
}
