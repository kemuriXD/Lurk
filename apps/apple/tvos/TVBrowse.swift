import SwiftUI

/// Browse, Live channels.
struct TVBrowse: View {
    let focus: TVFocus

    private var page: BrowsePage { focus.model.browse }
    private var live: LiveModel { page.live }

    var body: some View {
        ZStack(alignment: .topLeading) {
            list
            header
            notice
        }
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

    private var header: some View {
        TVHeader(title: "Browse") {
            HStack(spacing: CGFloat(8).onTV) {
                TVChip(title: "Categories", isChosen: false, isFocused: false)
                    .accessibilityAddTraits(.isButton)
                    .later(.categories)
                TVButton(spot: .liveChannels, focus: focus) {
                } label: {
                    TVChip(title: "Live channels", isChosen: true, isFocused: $0)
                }
                .accessibilityAddTraits(.isSelected)
                Spacer(minLength: 0)
                ForEach(ChannelFilter.allCases, id: \.self) { filter in
                    let isChosen = filter == live.snapshot.filter
                    TVButton(spot: .filter(filter), focus: focus) {
                        page.choose(filter)
                    } label: {
                        TVChip(title: filter.shortName, isChosen: isChosen, isFocused: $0)
                    }
                    .accessibilityLabel(filter.longName)
                    .accessibilityAddTraits(isChosen ? [.isSelected] : [])
                }
            }
        }
    }

    @ViewBuilder private var notice: some View {
        if let service = failed {
            TVNotice(text: "\(service.name) isn't responding. Trying again.")
                .frame(
                    width: (Tokens.Space.TV.contentStart + Tokens.Space.TV.contentWidth).onTV,
                    height: CGFloat(510).onTV, alignment: .bottomTrailing
                )
        }
    }

    /// The service whose part of the list is missing, or whose next page is.
    private var failed: Service? {
        guard case let .channels(notResponding) = live.snapshot.page else { return nil }
        return notResponding ?? live.snapshot.failedMore.first
    }
}

/// The channels, four to a row. Only those around the focus are drawn.
struct TVGrid: View {
    let focus: TVFocus
    @Environment(\.colors) private var colors
    @Environment(\.holdsStill) private var holdsStill
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private static let column = (Tokens.Space.TV.pictureWidth + 16).onTV

    private var grid: RowScroll { focus.model.browse.grid }

    var body: some View {
        ZStack(alignment: .topLeading) {
            if holdsStill {
                cards(at: RunningTime.stillAt)
            } else {
                TimelineView(.everyMinute) { cards(at: $0.date) }
            }
        }
        .offset(y: -CGFloat(grid.top) * RowScroll.step)
        .animation(grid.leapt || reduceMotion ? nil : .easeOut(duration: 0.25), value: grid.top)
        .padding(.leading, Tokens.Space.TV.contentStart.onTV)
        .padding(.top, Tokens.Space.TV.firstRow.onTV)
        .frame(width: CGFloat(960).onTV, height: CGFloat(540).onTV, alignment: .topLeading)
        .focusGroup()
        .overlay(alignment: .top) { edge }
    }

    private func cards(at now: Date) -> some View {
        let rows = focus.model.browse.live.snapshot.rows
        let drawn = grid.drawn.filter(rows.indices.contains).map { Drawn(index: $0, row: rows[$0]) }
        return ZStack(alignment: .topLeading) {
            ForEach(drawn) { card in
                TVButton(spot: .card(card.id), focus: focus) {
                    focus.model.open(card.row)
                } label: {
                    TVCard(row: card.row, isFocused: $0, now: now)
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

    /// Rows that have gone by disappear under the header.
    private var edge: some View {
        VStack(spacing: 0) {
            colors.background.frame(height: CGFloat(76).onTV)
            LinearGradient(
                colors: [colors.background, colors.background.opacity(0)], startPoint: .top, endPoint: .bottom
            )
            .frame(height: CGFloat(12).onTV)
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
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
                HStack(spacing: CGFloat(16).onTV) {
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
