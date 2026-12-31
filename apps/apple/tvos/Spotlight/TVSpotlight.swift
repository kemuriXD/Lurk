import SwiftUI

/// Spotlight: one big channel, and under it a row of live channels.
struct TVSpotlight: View {
    let focus: TVFocus

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var page: SpotlightPage { focus.model.spotlight }

    var body: some View {
        ZStack(alignment: .topLeading) {
            if let message = ListMessage(page.snapshot.page) {
                TVMessage(icon: message.icon, title: message.title, text: message.text) {
                    TVButton(spot: .answer, focus: focus) {
                        page.answer()
                    } label: {
                        TVPill(title: message.button, isFocused: $0)
                    }
                }
            } else if case .channels = page.snapshot.page {
                if let pick = page.snapshot.picked {
                    BigPicture(pick: pick)
                    BigPick(pick: pick, focus: focus)
                }
                // Above the big channel: a row that has gone by is behind its text, and has to be found from below.
                SpotlightRows(focus: focus)
                message
            } else {
                loading
            }
        }
    }

    /// Only the message fades. Around the whole page, the rows would lose a press right after it has opened.
    private var message: some View {
        ZStack {
            ServiceMessage(failed: page.failed, top: 20, focus: focus) { page.tryAgain() }
        }
        .animation(reduceMotion ? nil : .easeOut(duration: 0.2), value: page.failed)
    }

    private var loading: some View {
        TVButton(spot: .loading, focus: focus) {
        } label: { _ in
            SpotlightLoading()
        }
        .accessibilityLabel("Loading")
        .accessibilityRemoveTraits(.isButton)
        .focusGroup()
        .padding(.leading, SpotlightSpace.start)
    }
}

/// The rows of live channels. Only the one in its place can be seen. The others are there all the same: the system
/// looks for the next focus among what is drawn.
private struct SpotlightRows: View {
    let focus: TVFocus
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var page: SpotlightPage { focus.model.spotlight }
    private var shelves: Shelves { page.shelves }

    var body: some View {
        EveryMinute { now in
            ZStack(alignment: .topLeading) {
                ForEach(drawn) { row in
                    SpotlightRow(
                        row: row.row, shelf: row.shelf, isInPlace: row.place == shelves.row, now: now, focus: focus
                    )
                    .offset(y: CGFloat(row.place) * Shelves.step)
                    .transition(.identity)
                }
            }
        }
        .slid(down: -CGFloat(shelves.row) * Shelves.step)
        .animation(shelves.leapt || reduceMotion ? nil : .easeOut(duration: 0.25), value: shelves.row)
        .padding(.top, SpotlightSpace.title)
        .frame(width: CGFloat(960).onTV, height: CGFloat(540).onTV, alignment: .topLeading)
        .mask { sides }
        .mask { window }
    }

    // Two masks and not one inside the other: such a mask lost all it was made of when a row arrived during a slide,
    // and then hid every row for good.

    /// Cards that have gone by fade out before the edge of the one that is lifted.
    private var sides: some View {
        LinearGradient(
            stops: [.init(color: .clear, location: 21 / 960), .init(color: .black, location: 27 / 960)],
            startPoint: .leading, endPoint: .trailing
        )
    }

    /// From just above the row in its place.
    private var window: some View {
        LinearGradient(
            stops: [
                .init(color: .clear, location: 280 / 540), .init(color: .black, location: 294 / 540),
            ],
            startPoint: .top, endPoint: .bottom
        )
    }

    private var drawn: [Drawn] {
        let rows = page.snapshot.rows
        return shelves.drawn.filter(rows.indices.contains).map {
            Drawn(place: $0, row: rows[$0], shelf: shelves.rows[$0])
        }
    }

    private struct Drawn: Identifiable {
        let place: Int
        let row: SpotlightSnapshot.Row
        let shelf: Shelves.Shelf
        var id: String { row.id }
    }
}

/// A row's name and its cards, which run off the right edge of the screen.
private struct SpotlightRow: View {
    let row: SpotlightSnapshot.Row
    let shelf: Shelves.Shelf
    let isInPlace: Bool
    let now: Date
    let focus: TVFocus
    @Environment(\.colors) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: SpotlightRowTitle.gap) {
            SpotlightRowTitle(title: row.title).opacity(isInPlace ? 1 : 0)
            cards
                .frame(width: CGFloat(960).onTV - SpotlightSpace.start, alignment: .leading)
                .padding(.leading, SpotlightSpace.start)
                // From the edge of the screen on, where cards come in. A press to the left doesn't find them
                // outside of it.
                .focusGroup()
        }
    }

    private var cards: some View {
        ZStack(alignment: .topLeading) {
            ForEach(drawn) { card in
                TVButton(spot: .inRow(row.id, card.channel?.id), focus: focus, isLifted: card.channel != nil) {
                    if let channel = card.channel { focus.model.open(channel) }
                } label: { isFocused in
                    if let channel = card.channel {
                        TVCard(
                            row: channel, isFocused: isFocused, now: now,
                            place: TVSpot.inRow(row.id, channel.id).place(of: channel.id),
                            size: SpotlightSpace.picture
                        )
                    } else {
                        LoadingCards()
                    }
                }
                .accessibilityLabel(card.channel?.spoken ?? "Loading")
                .accessibilityRemoveTraits(card.channel == nil ? .isButton : [])
                .offset(x: CGFloat(card.index) * Shelves.column)
                .transition(.identity)
            }
        }
        .slid(across: -CGFloat(shelf.first) * Shelves.column)
        .animation(reduceMotion ? nil : .easeOut(duration: 0.25), value: shelf.first)
    }

    /// While the row waits, one button stands for all of it. It then becomes the first card. If it went away instead,
    /// a focus that had just reached it would be lost, and the system would put it in the menu.
    private var drawn: [Drawn] {
        guard !row.channels.isEmpty else { return [Drawn(id: Self.waiting, index: 0, channel: nil)] }
        return shelf.drawn.filter(row.channels.indices.contains).map {
            let channel = row.channels[$0]
            return Drawn(id: channel.id == shelf.heir ? Self.waiting : channel.id, index: $0, channel: channel)
        }
    }

    private static let waiting = "waiting"

    private struct Drawn: Identifiable {
        let id: String
        let index: Int
        let channel: StreamRowModel?
    }
}

private struct SpotlightRowTitle: View {
    let title: String
    @Environment(\.colors) private var colors

    private static let height = CGFloat(23).onTV
    /// To the cards below.
    static let gap = SpotlightSpace.row - SpotlightSpace.title - height

    var body: some View {
        Text(title)
            .textStyle(Tokens.Text.TV.section)
            .foregroundStyle(colors.text)
            .lineLimit(1)
            .frame(width: SpotlightSpace.width, height: Self.height, alignment: .leading)
            .padding(.leading, SpotlightSpace.start)
            .accessibilityAddTraits(.isHeader)
    }
}

/// The shape of a row while its channels are on the way.
private struct LoadingCards: View {
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: SpotlightSpace.gap) {
            ForEach(0..<4, id: \.self) { _ in card }
        }
        // What doesn't fit is cut by the screen.
        .frame(width: CGFloat(960).onTV - SpotlightSpace.start, alignment: .leading)
        .clipped()
    }

    private var card: some View {
        VStack(alignment: .leading, spacing: CGFloat(9).onTV) {
            RoundedRectangle(cornerRadius: Tokens.Space.TV.pictureCorner.onTV)
                .fill(colors.surface)
                .frame(width: SpotlightSpace.picture.width, height: SpotlightSpace.picture.height)
            HStack(spacing: CGFloat(9).onTV) {
                Circle().fill(colors.surface).frame(width: CGFloat(34).onTV, height: CGFloat(34).onTV)
                VStack(alignment: .leading, spacing: CGFloat(7).onTV) {
                    LoadingLine(width: 110, height: 11, corner: 5)
                    LoadingLine(width: 150, height: 9, corner: 4)
                }
                .padding(.bottom, CGFloat(1).onTV)
            }
            .frame(height: CGFloat(36).onTV)
        }
    }
}

private struct LoadingLine: View {
    let width: CGFloat
    let height: CGFloat
    let corner: CGFloat
    @Environment(\.colors) private var colors

    var body: some View {
        RoundedRectangle(cornerRadius: corner.onTV)
            .fill(colors.surface)
            .frame(width: width.onTV, height: height.onTV)
    }
}

/// The shape of the whole page while nothing is known yet.
private struct SpotlightLoading: View {
    var body: some View {
        ZStack(alignment: .topLeading) {
            LoadingLine(width: 96, height: 12, corner: 6).padding(.top, CGFloat(79).onTV)
            LoadingLine(width: 280, height: 40, corner: 12).padding(.top, CGFloat(107).onTV)
            LoadingLine(width: 340, height: 14, corner: 7).padding(.top, CGFloat(167).onTV)
            LoadingLine(width: 220, height: 12, corner: 6).padding(.top, CGFloat(197).onTV)
            VStack(alignment: .leading, spacing: SpotlightRowTitle.gap) {
                SpotlightRowTitle(title: "Live now").padding(.leading, -SpotlightSpace.start)
                LoadingCards()
            }
            .padding(.top, SpotlightSpace.title)
        }
    }
}
