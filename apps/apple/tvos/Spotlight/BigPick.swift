import SwiftUI

/// The big channel at the top of Spotlight: why it is there, whose it is, what is on, and the way in. Everything
/// stands where it is drawn, whatever the names are.
struct BigPick: View {
    let pick: StreamRowModel
    let focus: TVFocus
    @Environment(\.colors) private var colors

    static let width = CGFloat(460).onTV

    var body: some View {
        VStack(alignment: .leading, spacing: CGFloat(6).onTV) {
            about
            actions.padding(.top, CGFloat(10).onTV)
        }
        // Clear of the menu's button above it, and of the name of the row below.
        .padding(.top, CGFloat(73).onTV)
        .padding(.leading, SpotlightSpace.start)
    }

    private var about: some View {
        VStack(alignment: .leading, spacing: CGFloat(6).onTV) {
            Text("Popular now")
                .textStyle(Tokens.Text.TV.button)
                .foregroundStyle(colors.accent)
                .frame(height: CGFloat(21).onTV)
            Text(pick.name)
                .textStyle(Tokens.Text.TV.hero)
                .foregroundStyle(colors.text)
                // The longest names that Twitch and Kick allow fit then.
                .minimumScaleFactor(0.7)
                .frame(height: CGFloat(57).onTV)
                .accessibilityAddTraits(.isHeader)
                .accessibilityIdentifier("pick")
            Text(pick.title)
                .textStyle(Tokens.Text.TV.heroTitle)
                .foregroundStyle(colors.text)
                .frame(height: CGFloat(25).onTV)
            numbers.frame(height: CGFloat(21).onTV)
        }
        .lineLimit(1)
        .truncationMode(.tail)
        .frame(width: Self.width, alignment: .leading)
    }

    /// A long category is cut before the viewers are.
    private var numbers: some View {
        HStack(spacing: 0) {
            if let category = pick.category, !category.isEmpty {
                Text(category)
                Text("   ·   ").fixedSize()
            }
            Text("\(pick.viewers) watching").fixedSize()
        }
        .textStyle(Tokens.Text.TV.heroDetail)
        .foregroundStyle(colors.textQuiet)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("pick numbers")
    }

    private var actions: some View {
        HStack(spacing: CGFloat(12).onTV) {
            TVButton(spot: .watch, focus: focus) {
                focus.model.open(pick)
            } label: {
                TVPill(title: "Watch", ground: colors.surfaceHigh, isFocused: $0)
            }
            .accessibilityLabel("Watch \(pick.name)")
            TVPill(title: "Go to channel", ground: colors.surfaceHigh, isFocused: false)
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(.isButton)
                .later(.channelPage)
        }
        .frame(width: SpotlightSpace.width, alignment: .leading)
        .focusGroup()
    }
}

/// The big channel's picture, which fades into the page to the left and at the bottom. One gives way to the next
/// without anything moving.
struct BigPicture: View {
    let pick: StreamRowModel
    @Environment(\.colors) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            Picture(address: pick.picture, channel: pick.id, ground: colors.background)
                .id(pick.id)
                .transition(.opacity)
        }
        .animation(reduceMotion ? nil : .easeInOut(duration: 0.3), value: pick.id)
        .overlay { fade([(1, 0), (0.86, 0.3), (0.25, 0.62), (0, 1)], from: .leading, to: .trailing) }
        .overlay { fade([(0, 0), (0.1, 0.45), (0.8, 0.72), (1, 1)], from: .top, to: .bottom) }
        .frame(width: CGFloat(832).onTV, height: CGFloat(468).onTV)
        .placed(TVSpot.watch.place(of: pick.id))
        .padding(.leading, CGFloat(128).onTV)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    /// The page's own colour, as strong as given at each place.
    private func fade(_ stops: [(Double, CGFloat)], from start: UnitPoint, to end: UnitPoint) -> some View {
        LinearGradient(
            stops: stops.map { .init(color: colors.background.opacity($0.0), location: $0.1) },
            startPoint: start, endPoint: end
        )
    }
}
