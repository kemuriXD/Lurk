import SwiftUI

/// The pages and the bar that leads to them. From 26 the system's own bar, in glass, which shrinks while the list
/// moves up. Before that, and where the system's can't be read, ours in the same places.
struct PhoneTabs: View {
    @Bindable var model: PhoneModel
    @Environment(\.asksForSolid) private var asksForSolid

    var body: some View {
        if #available(iOS 26, *), !SystemBars.areWrong(lessTransparency: asksForSolid) {
            GlassTabs(tab: $model.tab, live: model.live)
        } else {
            FloatingTabs18(tab: $model.tab, live: model.live)
        }
    }
}

@available(iOS 26, *)
private struct GlassTabs: View {
    @Binding var tab: PhoneModel.Tab
    let live: LiveModel
    @Environment(\.colors) private var colors

    private enum Place {
        case following, browse, search
    }

    var body: some View {
        TabView(selection: place) {
            Tab(value: Place.following) {
                // 26.0 leaves the other page where VoiceOver finds it.
                FollowingScreen { tab = .browse }.accessibilityHidden(true, isEnabled: tab != .following)
            } label: {
                label("Following", .heart)
            }
            Tab(value: Place.browse) {
                LiveScreen(model: live).accessibilityHidden(true, isEnabled: tab != .browse)
            } label: {
                label("Browse", .grid)
            }
            search
        }
        .tint(colors.accent)
        .tabBarMinimizeBehavior(.onScrollDown)
    }

    /// Apart from the others at the end of the bar. 27 has a role of its own for that.
    @TabContentBuilder<Place> private var search: some TabContent<Place> {
        if #available(iOS 27, *) {
            Tab(value: Place.search, role: .prominent) {
                Color.clear
            } label: {
                label("Search", .search)
            }
            .disabled(true)
        } else {
            Tab(value: Place.search, role: .search) {
                Color.clear
            } label: {
                label("Search", .search)
            }
            .disabled(true)
        }
    }

    private func label(_ title: String, _ icon: IconName) -> some View {
        Label {
            Text(title)
        } icon: {
            Image(icon.rawValue).renderingMode(.template)
        }
    }

    /// Search comes later, so nothing leads to it.
    private var place: Binding<Place> {
        Binding {
            tab == .following ? .following : .browse
        } set: { place in
            switch place {
            case .following: tab = .following
            case .browse: tab = .browse
            case .search: break
            }
        }
    }
}
