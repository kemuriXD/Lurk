import SwiftUI

/// The sheet and the dimmed page behind it. Swiping it down or pressing beside it closes it.
struct FilterSheetLayer: View {
    let model: LiveModel
    @Environment(\.colors) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @GestureState private var drag: CGFloat = 0

    var body: some View {
        ZStack(alignment: .bottom) {
            if model.isChoosingFilter {
                colors.dim
                    .onTapGesture { close() }
                    .transition(.opacity)
                    .accessibilityHidden(true)
                FilterSheet(chosen: model.snapshot.filter) { model.choose($0) }
                    .offset(y: max(0, drag))
                    .gesture(swipe)
                    .transition(reduceMotion ? .opacity : .move(edge: .bottom))
                    .accessibilityAddTraits(.isModal)
                    .accessibilityAction(.escape) { close() }
            }
        }
        .animation(.easeOut(duration: 0.25), value: model.isChoosingFilter)
    }

    private var swipe: some Gesture {
        DragGesture()
            .updating($drag) { value, drag, _ in drag = value.translation.height }
            .onEnded { value in
                if value.translation.height > 60 { close() }
            }
    }

    private func close() {
        model.isChoosingFilter = false
    }
}

struct FilterSheet: View {
    let chosen: ChannelFilter
    let choose: (ChannelFilter) -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(spacing: 4) {
            Capsule()
                .fill(colors.textQuiet.opacity(0.5))
                .frame(width: 36, height: 4)
                .accessibilityHidden(true)
            Text("Show channels from")
                .textStyle(Tokens.Text.Phone.sheet)
                .foregroundStyle(colors.text)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.top, 16)
                .padding(.bottom, 10)
                .accessibilityAddTraits(.isHeader)
            ForEach(ChannelFilter.allCases, id: \.self) { filter in
                FilterOption(filter: filter, isChosen: filter == chosen) { choose(filter) }
            }
        }
        .padding(.top, 12)
        .padding(.bottom, 36)
        .padding(.horizontal, Tokens.Space.Phone.margin)
        .background(colors.surface, in: UnevenRoundedRectangle(topLeadingRadius: 28, topTrailingRadius: 28))
    }
}

private struct FilterOption: View {
    let filter: ChannelFilter
    let isChosen: Bool
    let action: () -> Void
    @Environment(\.colors) private var colors

    var body: some View {
        Button(action: action) {
            HStack(spacing: 14) {
                marks
                Text(filter.longName)
                    .textStyle(isChosen ? Tokens.Text.Phone.name : Tokens.Text.Phone.tab)
                    .foregroundStyle(colors.text)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if isChosen {
                    Icon(name: .check, side: 22).foregroundStyle(colors.accent)
                }
            }
            .padding(.horizontal, 18)
            .frame(minHeight: 60)
            .background(isChosen ? colors.surfaceHigh : .clear, in: RoundedRectangle(cornerRadius: 18))
            .contentShape(Rectangle())
        }
        .buttonStyle(PressStyle(kind: .button))
        .accessibilityAddTraits(isChosen ? [.isSelected] : [])
    }

    @ViewBuilder private var marks: some View {
        if let service = filter.service {
            PlatformBadge(service: service, side: 24)
        } else {
            HStack(spacing: -6) {
                PlatformBadge(service: .twitch, side: 20)
                PlatformBadge(service: .kick, side: 20)
            }
        }
    }
}
