import SwiftUI

/// The pages before 26, each kept as it was left, with our own bar over their lower end.
struct FloatingTabs18: View {
    @Binding var tab: PhoneModel.Tab
    let live: LiveModel
    /// How far the bar reaches into the part of the screen that lists keep free.
    @State private var taken: CGFloat = 0

    var body: some View {
        ZStack {
            FollowingScreen { tab = .browse }.shown(tab == .following)
            LiveScreen(model: live).shown(tab == .browse)
        }
        .environment(\.roomForBar, FloatingBar18.height + FloatingBar18.gap(over: taken) - taken)
        .animation(.easeInOut(duration: 0.15), value: tab)
        .overlay(alignment: .bottom) {
            FloatingBar18(tab: $tab).padding(.bottom, FloatingBar18.gap(over: taken) - taken)
        }
        .onGeometryChange(for: CGFloat.self) {
            $0.safeAreaInsets.bottom
        } action: {
            taken = $0
        }
    }
}

extension EnvironmentValues {
    /// What our own bar takes of a page's lower end. The system's own bar says so itself.
    @Entry var roomForBar: CGFloat = 0
}

extension View {
    /// Keeps a page that isn't seen as it was left, out of reach.
    fileprivate func shown(_ isShown: Bool) -> some View {
        opacity(isShown ? 1 : 0).allowsHitTesting(isShown).accessibilityHidden(true, isEnabled: !isShown)
    }
}

/// The bar in the places of the system's own glass one, for the systems before it.
struct FloatingBar18: View {
    @Binding var tab: PhoneModel.Tab
    @Environment(\.colors) private var colors
    @Environment(\.colorScheme) private var scheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    static let height: CGFloat = 62
    private static let tabSize = CGSize(width: 94, height: 54)

    /// Under the bar, down to the end of the screen: less on a phone with a home button.
    static func gap(over taken: CGFloat) -> CGFloat { taken > 0 ? 18 : 12 }

    var body: some View {
        HStack {
            tabs
            Spacer()
            search
        }
        .padding(.horizontal, 21)
        .background(alignment: .top) { fade }
        // Bars don't grow with the text, like the system's own.
        .dynamicTypeSize(.large)
    }

    private var tabs: some View {
        HStack(spacing: 0) {
            item("Following", .heart, .following)
            item("Browse", .grid, .browse)
        }
        .background(alignment: tab == .following ? .leading : .trailing) {
            Capsule()
                .fill(colors.text.opacity(0.16))
                .frame(width: Self.tabSize.width, height: Self.tabSize.height)
        }
        .animation(reduceMotion ? nil : .easeInOut(duration: 0.25), value: tab)
        .padding(4)
        .lurkGlass(in: Capsule(), over: .page)
    }

    private func item(_ title: String, _ icon: IconName, _ place: PhoneModel.Tab) -> some View {
        Button {
            tab = place
        } label: {
            VStack(spacing: 2) {
                Icon(name: icon, side: 22)
                Text(title).textStyle(Self.label).lineLimit(1)
            }
            .foregroundStyle(tab == place ? colors.accent : colors.text)
            .frame(width: Self.tabSize.width, height: Self.tabSize.height)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressStyle(kind: .button))
        .accessibilityAddTraits(tab == place ? [.isSelected] : [])
    }

    private static let label = TextToken(size: 11, weight: .medium, line: nil, tracking: 0)

    /// Only its icon is dimmed while search comes later: the circle stays as it is over the list.
    private var search: some View {
        Button {
        } label: {
            Icon(name: .search, side: 25)
                .foregroundStyle(colors.text)
                .frame(width: Self.height, height: Self.height)
                .contentShape(Circle())
        }
        .buttonStyle(PressStyle(kind: .button))
        .accessibilityLabel("Search")
        .later(.search)
        .lurkGlass(in: Circle(), over: .page)
    }

    /// The list fades out under the bar.
    private var fade: some View {
        let end = scheme == .dark ? Color.black : colors.background
        return LinearGradient(colors: [end.opacity(0), end.opacity(0.85)], startPoint: .top, endPoint: .bottom)
            .frame(height: 166)
            .padding(.top, -60)
            .allowsHitTesting(false)
    }
}
