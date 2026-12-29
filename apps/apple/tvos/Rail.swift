import SwiftUI

/// The menu on the left: a slim column of icons, which opens over the page while it has the focus.
///
/// Its names fade in and out, but what can have the focus is as wide as it is to be at once: while a menu that closes
/// still lies over a card, a press to the left finds nothing.
struct Rail: View {
    let focus: TVFocus
    @Environment(\.colors) private var colors

    static let side = CGFloat(44).onTV
    static let fade = Animation.easeOut(duration: 0.2)
    private static let gap = CGFloat(10).onTV

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            account
            Spacer(minLength: 0)
            VStack(alignment: .leading, spacing: Self.gap) {
                ForEach(TVPlace.allCases.filter { $0 != .settings }, id: \.self) { item($0) }
            }
            Spacer(minLength: 0)
            item(.settings)
        }
        .padding(.vertical, CGFloat(30).onTV)
        // No wider than what is drawn: the focus only looks to the left of a card for what is wholly there.
        .frame(width: isOpen ? CGFloat(170).onTV : Self.side, height: CGFloat(540).onTV, alignment: .leading)
        .focusGroup()
        .onMoveCommand { if $0 == .right { focus.model.leaveMenu() } }
        // The bare icons, and not the boxes around them, stand 40 from the edge.
        .padding(.leading, CGFloat(29).onTV)
    }

    private var isOpen: Bool { focus.model.isMenuOpen }

    private var account: some View {
        RailLine(title: "Sign in", isOpen: isOpen, colour: colors.text) {
            Icon(name: .person, side: CGFloat(26).onTV)
                .foregroundStyle(colors.text)
                .frame(width: Self.side, height: Self.side)
                .background(colors.surfaceHigh, in: Circle())
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Sign in")
        .later(.signIn)
    }

    private func item(_ place: TVPlace) -> some View {
        TVButton(spot: .menu(place), focus: focus) {
            focus.model.open(place)
        } label: { isFocused in
            let isCurrent = place == focus.model.place
            let colour = isFocused ? colors.onText : isCurrent ? colors.text : colors.textQuiet
            RailLine(title: place.name, isOpen: isOpen, colour: colour) {
                Icon(name: place.icon, side: CGFloat(22).onTV)
                    .foregroundStyle(colour)
                    .frame(width: Self.side, height: Self.side)
            }
            .background(alignment: .leading) {
                RoundedRectangle(cornerRadius: CGFloat(14).onTV)
                    .fill(isFocused ? colors.text : isCurrent ? colors.surfaceHigh : .clear)
                    .frame(width: isFocused ? nil : Self.side)
            }
        }
        .accessibilityLabel(place.name)
        .accessibilityAddTraits(place == focus.model.place ? [.isSelected] : [])
        .notYet(!place.isReady)
    }
}

/// An icon of the menu, and beside it its name while the menu is open.
private struct RailLine<Icon: View>: View {
    let title: String
    let isOpen: Bool
    let colour: Color
    @ViewBuilder let icon: Icon
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        HStack(spacing: CGFloat(12).onTV) {
            icon
            if isOpen {
                Text(title)
                    .textStyle(Tokens.Text.TV.menu)
                    .foregroundStyle(colour)
                    .fixedSize()
                    .transition(.opacity)
            }
        }
        .animation(reduceMotion ? nil : Rail.fade, value: isOpen)
        .frame(width: isOpen ? CGFloat(170).onTV : Rail.side, alignment: .leading)
    }
}

/// Lies over the page while the menu is open: solid behind the menu, thinner to the right.
struct RailShade: View {
    @Environment(\.colors) private var colors

    var body: some View {
        LinearGradient(
            stops: [
                .init(color: colors.background, location: 0),
                .init(color: colors.background.opacity(0.97), location: 0.26),
                .init(color: colors.background.opacity(0.45), location: 0.6),
                .init(color: colors.background.opacity(0.45), location: 1),
            ],
            startPoint: .leading, endPoint: .trailing
        )
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}
