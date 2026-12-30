import SwiftUI

/// Browse, Live channels.
struct TVBrowse: View {
    let focus: TVFocus
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var page: BrowsePage { focus.model.browse }
    private var live: LiveModel { page.live }

    var body: some View {
        ZStack(alignment: .topLeading) {
            list
            header
            message
        }
        .animation(reduceMotion ? nil : .easeOut(duration: 0.2), value: page.failed)
        .frame(width: TVWatch.size.width, height: TVWatch.size.height, alignment: .topLeading)
        .slid(down: -page.down)
        .animation(page.grid.leapt || reduceMotion ? nil : RowScroll.slide, value: page.down)
    }

    @ViewBuilder private var list: some View {
        if case .channels = live.snapshot.page {
            TVGrid(focus: focus)
        } else if let message = ListMessage(live.snapshot.page) {
            TVMessage(icon: message.icon, title: message.title, text: message.text) {
                TVButton(spot: .answer, focus: focus) {
                    page.answer(message)
                } label: {
                    TVPill(title: message.button, marks: message.mark.map { [$0] } ?? [], isFocused: $0)
                }
            }
        } else {
            TVButton(spot: .loading, focus: focus) {
            } label: { _ in
                TVLoading()
            }
            .accessibilityLabel("Loading")
            .accessibilityRemoveTraits(.isButton)
            .focusGroup()
            .padding(.leading, Tokens.Space.TV.contentStart.onTV)
            .padding(.top, Tokens.Space.TV.firstRow.onTV)
        }
    }

    /// The page tabs in the middle and the filter at the right, on the line of the menu's button.
    private var header: some View {
        ZStack {
            BrowseSwitch(focus: focus)
            if live.snapshot.page.canBeFiltered {
                FilterButton(focus: focus).frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
        .frame(width: Tokens.Space.TV.contentWidth.onTV, height: CGFloat(32).onTV)
        .focusGroup()
        .padding(.leading, Tokens.Space.TV.contentStart.onTV)
        .padding(.top, CGFloat(24).onTV)
    }

    /// Reached from every column, so what takes the press is as wide as the page.
    @ViewBuilder private var message: some View {
        if let service = page.failed {
            MessagePill(text: "\(service.name) isn't responding", focus: focus) { page.tryAgain() }
                .frame(width: Tokens.Space.TV.contentWidth.onTV)
                .focusGroup()
                .padding(.leading, Tokens.Space.TV.contentStart.onTV)
                .padding(.top, CGFloat(68).onTV)
                .transition(.opacity)
        }
    }
}

/// The page tabs of Browse.
private struct BrowseSwitch: View {
    let focus: TVFocus
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: 0) {
            Text("Categories")
                .foregroundStyle(colors.text)
                .frame(width: CGFloat(124).onTV, height: CGFloat(28).onTV)
                .accessibilityAddTraits(.isButton)
                .later(.categories)
            TVButton(spot: .liveChannels, focus: focus) {
            } label: { isFocused in
                Text("Live channels")
                    .foregroundStyle(isFocused ? colors.onText : colors.text)
                    .frame(width: CGFloat(132).onTV, height: CGFloat(28).onTV)
                    .background(isFocused ? colors.text : .white.opacity(0.2), in: Capsule())
            }
            .accessibilityAddTraits(.isSelected)
        }
        .textStyle(Tokens.Text.TV.chip)
        .padding(CGFloat(2).onTV)
        .lurkGlass(in: Capsule(), over: .page)
    }
}

/// Whose channels are shown, and the system's menu to choose it with.
private struct FilterButton: View {
    let focus: TVFocus
    @Environment(\.colors) private var colors

    private var page: BrowsePage { focus.model.browse }
    private var filter: ChannelFilter { page.live.snapshot.filter }

    var body: some View {
        let isFocused = focus.model.focused == .filter
        Menu {
            Picker("Filter", selection: Binding(get: { filter }, set: { page.choose($0) })) {
                ForEach(ChannelFilter.allCases, id: \.self) { Text($0.shortName).tag($0) }
            }
            .pickerStyle(.inline)
            .labelsHidden()
        } label: {
            HStack(spacing: CGFloat(8).onTV) {
                Icon(name: .filter, side: CGFloat(16).onTV)
                Text(filter.shortName).textStyle(Tokens.Text.TV.chip).fixedSize()
            }
            .foregroundStyle(isFocused ? colors.onText : colors.text)
            .padding(.horizontal, CGFloat(14).onTV)
            .frame(height: CGFloat(32).onTV)
            .background(isFocused ? colors.text : .clear, in: Capsule())
            .lurkGlass(in: Capsule(), over: .page)
        }
        .menuStyle(.button)
        .buttonStyle(TVPressStyle())
        .focusEffectDisabled()
        .focused(focus.state, equals: .filter)
        .disabled(!focus.model.canFocus(.filter))
        // tvOS 18 keeps some room free above the label.
        .frame(height: CGFloat(32).onTV, alignment: .bottom)
        .accessibilityLabel(filter.longName)
        .accessibilityIdentifier(TVSpot.filter.identifier)
    }
}

/// The channels, three to a row. Only those around the focus are drawn.
struct TVGrid: View {
    let focus: TVFocus

    private static let column = Tokens.Space.TV.cardStep.onTV

    private var page: BrowsePage { focus.model.browse }
    private var grid: RowScroll { page.grid }

    var body: some View {
        EveryMinute { cards(at: $0) }
            .padding(.leading, Tokens.Space.TV.contentStart.onTV)
            // As high as the whole list, or rows further down can't be reached. It doesn't cover the header, which
            // couldn't be reached either then.
            .frame(width: TVWatch.size.width, height: grid.height, alignment: .topLeading)
            .focusGroup()
            .padding(.top, Tokens.Space.TV.firstRow.onTV + room)
    }

    /// For the message. Further down it can't be seen, and nothing moves for it.
    private var room: CGFloat { page.failed != nil && grid.top == 0 ? Tokens.Space.TV.messageRoom.onTV : 0 }

    private func cards(at now: Date) -> some View {
        let rows = focus.model.browse.live.snapshot.rows
        let drawn = grid.drawn.filter(rows.indices.contains).map { Drawn(index: $0, row: rows[$0]) }
        return ZStack(alignment: .topLeading) {
            ForEach(drawn) { card in
                TVButton(spot: .card(card.id), focus: focus, isLifted: true) {
                    focus.model.open(card.row)
                } label: {
                    TVCard(row: card.row, isFocused: $0, now: now, place: TVSpot.card(card.id).place(of: card.id))
                }
                .accessibilityLabel(card.row.spoken)
                .offset(
                    x: CGFloat(card.index % RowScroll.columns) * Self.column,
                    y: CGFloat(card.index / RowScroll.columns) * RowScroll.step
                )
                .transition(.identity)
            }
        }
    }

    private struct Drawn: Identifiable {
        let index: Int
        let row: StreamRowModel
        var id: String { row.id }
    }
}

/// The shape of the grid while its first page is on the way.
private struct TVLoading: View {
    @Environment(\.colors) private var colors

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(0..<3, id: \.self) { _ in
                HStack(spacing: (Tokens.Space.TV.cardStep - Tokens.Space.TV.pictureWidth).onTV) {
                    ForEach(0..<RowScroll.columns, id: \.self) { _ in card }
                }
                .frame(height: RowScroll.step, alignment: .top)
            }
        }
        // What doesn't fit is cut by the screen. The focus needs a frame that lies on it.
        .frame(height: CGFloat(540 - Tokens.Space.TV.firstRow).onTV, alignment: .top)
        .clipped()
    }

    private var card: some View {
        VStack(alignment: .leading, spacing: 0) {
            RoundedRectangle(cornerRadius: Tokens.Space.TV.pictureCorner.onTV)
                .fill(colors.surface)
                .frame(width: Tokens.Space.TV.pictureWidth.onTV, height: Tokens.Space.TV.pictureHeight.onTV)
            line(110, height: 12, colour: colors.surfaceHigh).padding(.top, CGFloat(13).onTV)
            line(70, height: 10, colour: colors.surface).padding(.top, CGFloat(8).onTV)
        }
    }

    private func line(_ width: CGFloat, height: CGFloat, colour: Color) -> some View {
        RoundedRectangle(cornerRadius: CGFloat(5).onTV).fill(colour).frame(width: width.onTV, height: height.onTV)
    }
}
