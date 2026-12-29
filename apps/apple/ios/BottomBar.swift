import SwiftUI

/// What is used often sits low: the filter button, the tab bar and search in its own circle beside it.
struct BottomBar: View {
    @Binding var tab: PhoneModel.Tab
    /// nil: no filter button.
    let filter: ChannelFilter?
    let bottom: CGFloat
    let chooseFilter: () -> Void
    @Environment(\.colors) private var colors
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        VStack(spacing: 12) {
            if let filter {
                FilterButton(filter: filter, action: chooseFilter)
                    .frame(maxWidth: .infinity, alignment: .trailing)
            }
            HStack(spacing: 12) {
                tabs
                search
            }
        }
        .padding(.horizontal, Tokens.Space.Phone.margin)
        .padding(.bottom, bottom)
        .background(alignment: .bottom) { fade }
        // Bars don't grow past this, like the system's own.
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
    }

    private var tabs: some View {
        HStack(spacing: 0) {
            TabItem(title: "Following", icon: .heart, isChosen: tab == .following) { tab = .following }
            TabItem(title: "Browse", icon: .grid, isChosen: tab == .browse) { tab = .browse }
        }
        .padding(6)
        .floating(RoundedRectangle(cornerRadius: 30), colors: colors)
    }

    /// Only its icon is dimmed while search comes later: the circle stays solid over the list.
    private var search: some View {
        Button {
        } label: {
            Icon(name: .search, side: 22)
                .foregroundStyle(colors.textQuiet)
                .frame(width: 68, height: 68)
        }
        .buttonStyle(PressStyle(kind: .button))
        .accessibilityLabel("Search")
        .later(.search)
        .floating(Circle(), colors: colors)
    }

    /// The list fades out under the bar.
    private var fade: some View {
        let end = scheme == .dark ? Color.black : colors.background
        return LinearGradient(colors: [end.opacity(0), end.opacity(0.85)], startPoint: .top, endPoint: .bottom)
            .frame(height: 166)
            .allowsHitTesting(false)
    }
}

private struct TabItem: View {
    let title: String
    let icon: IconName
    let isChosen: Bool
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Button(action: action) {
            VStack(spacing: 3) {
                Icon(name: icon, side: 22)
                    .foregroundStyle(isChosen ? colors.accent : colors.textQuiet)
                Text(title)
                    .textStyle(isChosen ? Tokens.Text.Phone.barChosen : Tokens.Text.Phone.bar)
                    .foregroundStyle(isChosen ? colors.text : colors.textQuiet)
                    .lineLimit(1)
            }
            .padding(.top, 8)
            .padding(.bottom, 7)
            .frame(maxWidth: .infinity, minHeight: 56)
            .background(isChosen ? colors.surfaceHigh : .clear, in: RoundedRectangle(cornerRadius: 24))
            .contentShape(Rectangle())
        }
        .buttonStyle(PressStyle(kind: .button))
        .accessibilityAddTraits(isChosen ? [.isSelected] : [])
    }
}

/// The one button that says which services the list shows.
private struct FilterButton: View {
    let filter: ChannelFilter
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Button(action: action) {
            HStack(spacing: 9) {
                Icon(name: .filter, side: 20)
                Text(filter.shortName).textStyle(Tokens.Text.Phone.filter)
            }
            .foregroundStyle(colors.text)
            .padding(.leading, 17)
            .padding(.trailing, 20)
            .frame(minHeight: Tokens.Space.Phone.touch)
            .floating(Capsule(), colors: colors)
        }
        .buttonStyle(PressStyle(kind: .button))
        .accessibilityLabel("Show channels from \(filter.longName)")
    }
}

extension View {
    /// A surface that floats over the list, with a faint edge.
    fileprivate func floating(_ shape: some InsettableShape, colors: ColorTokens) -> some View {
        background(colors.surface, in: shape)
            .overlay(shape.strokeBorder(.white.opacity(0.08), lineWidth: 1))
            .contentShape(shape)
    }
}
