import SwiftUI

/// Spotlight: one big channel, and under it a row of live channels with the name of the next row.
struct TVSpotlight: View {
    let focus: TVFocus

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
            } else if case let .channels(failed) = page.snapshot.page {
                if let pick = page.snapshot.picked {
                    BigPicture(pick: pick)
                    BigPick(pick: pick, focus: focus)
                }
                // Above the big channel: a row that has gone by is behind its text, and has to be found from below.
                SpotlightRows(focus: focus)
                if let failed { notice(failed) }
            } else {
                loading
            }
        }
    }

    private func notice(_ service: Service) -> some View {
        TVNotice(text: "\(service.name) isn't responding. Trying again.")
            .frame(
                width: (Tokens.Space.TV.contentStart + Tokens.Space.TV.contentWidth).onTV, alignment: .topTrailing
            )
            .padding(.top, CGFloat(30).onTV)
    }

    private var loading: some View {
        TVButton(spot: .loading, focus: focus) {
        } label: { _ in
            SpotlightLoading()
        }
        .accessibilityLabel("Loading")
        .accessibilityRemoveTraits(.isButton)
        .focusGroup()
        .padding(.leading, Tokens.Space.TV.contentStart.onTV)
    }
}

/// The rows of live channels. Only the one in its place can be seen, with the name of the next below it. The others
/// are there all the same: the system looks for the next focus among what is drawn.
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
        .padding(.top, CGFloat(298).onTV)
        .frame(width: CGFloat(960).onTV, height: CGFloat(540).onTV, alignment: .topLeading)
        .mask { sides }
        .mask { window }
    }

    // Two masks and not one inside the other: such a mask lost all it was made of when a row arrived during a slide,
    // and then hid every row for good.

    /// From where the cards start.
    private var sides: some View {
        LinearGradient(
            stops: [.init(color: .clear, location: 96 / 960), .init(color: .black, location: 107 / 960)],
            startPoint: .leading, endPoint: .trailing
        )
    }

    /// From just above the row in its place to the name of the next.
    private var window: some View {
        LinearGradient(
            stops: [
                .init(color: .clear, location: 278 / 540), .init(color: .black, location: 294 / 540),
                .init(color: .black, location: 529 / 540), .init(color: .clear, location: 534 / 540),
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
        VStack(alignment: .leading, spacing: CGFloat(10).onTV) {
            SpotlightRowTitle(title: row.title).opacity(isInPlace ? 1 : 0.45)
            cards
                .frame(width: CGFloat(960 - Tokens.Space.TV.contentStart).onTV, alignment: .leading)
                .padding(.leading, Tokens.Space.TV.contentStart.onTV)
                // From the edge of the screen on, where cards come in. A press to the left doesn't find them
                // outside of it.
                .focusGroup()
        }
    }

    private var cards: some View {
        ZStack(alignment: .topLeading) {
            ForEach(drawn) { card in
                TVButton(spot: .inRow(row.id, card.channel?.id), focus: focus) {
                    if let channel = card.channel { focus.model.open(channel) }
                } label: { isFocused in
                    if let channel = card.channel {
                        TVCard(
                            row: channel, isFocused: isFocused, now: now,
                            place: TVSpot.inRow(row.id, channel.id).place(of: channel.id)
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

    var body: some View {
        Text(title)
            .textStyle(Tokens.Text.TV.section)
            .foregroundStyle(colors.text)
            .lineLimit(1)
            .frame(width: Tokens.Space.TV.contentWidth.onTV, height: CGFloat(23).onTV, alignment: .leading)
            .padding(.leading, Tokens.Space.TV.contentStart.onTV)
            .accessibilityAddTraits(.isHeader)
    }
}

/// The shape of a row while its channels are on the way.
private struct LoadingCards: View {
    @Environment(\.colors) private var colors

    var body: some View {
        HStack(spacing: CGFloat(16).onTV) {
            ForEach(0..<5, id: \.self) { _ in card }
        }
        // What doesn't fit is cut by the screen.
        .frame(width: CGFloat(960 - Tokens.Space.TV.contentStart).onTV, alignment: .leading)
        .clipped()
    }

    private var card: some View {
        VStack(alignment: .leading, spacing: CGFloat(9).onTV) {
            RoundedRectangle(cornerRadius: Tokens.Space.TV.pictureCorner.onTV)
                .fill(colors.surface)
                .frame(width: Tokens.Space.TV.pictureWidth.onTV, height: Tokens.Space.TV.pictureHeight.onTV)
            HStack(spacing: CGFloat(9).onTV) {
                Circle().fill(colors.surface).frame(width: CGFloat(34).onTV, height: CGFloat(34).onTV)
                VStack(alignment: .leading, spacing: CGFloat(7).onTV) {
                    LoadingLine(width: 96, height: 11, corner: 5)
                    LoadingLine(width: 64, height: 9, corner: 4)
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
            VStack(alignment: .leading, spacing: CGFloat(16).onTV) {
                LoadingLine(width: 96, height: 14, corner: 7)
                LoadingLine(width: 280, height: 40, corner: 10)
                LoadingLine(width: 360, height: 16, corner: 8)
                LoadingLine(width: 220, height: 14, corner: 7)
            }
            .padding(.top, CGFloat(58).onTV)
            VStack(alignment: .leading, spacing: CGFloat(10).onTV) {
                SpotlightRowTitle(title: "Live now").padding(.leading, -Tokens.Space.TV.contentStart.onTV)
                LoadingCards()
            }
            .padding(.top, CGFloat(298).onTV)
        }
    }
}
