import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// The line around the chosen card, for those who want less motion. Without it the system lifts the card.
@MainActor
@Suite(.serialized)
struct TVCardTests {
    private static let thickness: CGFloat = 6

    @Test(arguments: [(true, true), (true, false), (false, true), (false, false)])
    func theLineIsThereWithTheFocusAndLessMotionOnly(isFocused: Bool, lessMotion: Bool) throws {
        let screen = try TVScreen(
            card(isFocused: isFocused)
                .environment(\.holdsStill, true)
                .environment(\._accessibilityReduceMotion, lessMotion)
                .padding(100)
                .frame(width: TVScreen.size.width, height: TVScreen.size.height, alignment: .topLeading)
                .background(.black)
        )
        defer { screen.close() }
        let picture = CGRect(x: 100, y: 100, width: 560, height: 314)
        let seen = try Brightness(screen.window.pictureAtRest(scale: 1))
        #expect(line(around: picture, in: seen) == (isFocused && lessMotion ? .whole : .none))
    }

    /// The text goes down as far as the system lets the picture grow, and where nothing grows it stays.
    @Test func theTextMovesOnlyWithAPictureThatIsLifted() {
        let size = CGSize(width: 560, height: 314)
        let lifted: CGFloat = if #available(tvOS 26, *) { 12 } else { 17 }
        #expect(abs(TVCard.drop(of: size, hasFocus: true, lessMotion: false) - lifted) < 0.5)
        #expect(TVCard.drop(of: size, hasFocus: true, lessMotion: true) == 0)
        #expect(TVCard.drop(of: size, hasFocus: false, lessMotion: false) == 0)
    }

    @Test func theLineTakesNoRoom() {
        let sizes = [(true, true), (true, false), (false, true), (false, false)].map { isFocused, lessMotion in
            UIHostingController(
                rootView: card(isFocused: isFocused).environment(\._accessibilityReduceMotion, lessMotion)
            ).sizeThatFits(in: TVScreen.size)
        }
        #expect(Set(sizes.map { "\($0)" }).count == 1)
    }

    /// The first and the last of a row, in the first row, the next one and the last one.
    @Test(arguments: [0, 2, 3, 5, 15, 16]) func nothingCutsItOffInBrowse(index: Int) async throws {
        let model = TVModel(FakeFeed(liveState(channels)), hasMenu: false)
        let following = await model.opened()
        defer { following.cancel() }
        model.focusMoved(to: .card(model.browse.grid.ids[index]))
        let space = Tokens.Space.TV.self
        let picture = CGRect(
            x: (space.contentStart + CGFloat(index % RowScroll.columns) * space.cardStep).onTV,
            y: space.firstRow.onTV + CGFloat(index / RowScroll.columns) * RowScroll.step - model.browse.grid.down,
            width: space.pictureWidth.onTV, height: space.pictureHeight.onTV
        )
        try await expectWholeLine(around: picture, model)
    }

    /// Each of the three places in a row, before and after the row has moved, and in the second row.
    @Test(arguments: [([0], 0, 0), ([2], 2, 0), ([7], 2, 0), ([7, 5], 0, 0), ([0], 0, 1)])
    func nothingCutsItOffInSpotlight(steps: [Int], place: Int, row: Int) async throws {
        let rows = [spotlightRow(nil, channels), spotlightRow("Just Chatting", Array(channels.reversed()))]
        let model = TVModel(FakeFeed(), spotlight: FakeSpotlight(spotlightState(rows)), hasMenu: false)
        model.openingEnded()
        let following = Task { await model.spotlight.follow() }
        defer { following.cancel() }
        await settle(until: { !model.spotlight.snapshot.rows.isEmpty })
        model.open(.spotlight)
        model.focusMoved(to: model.wish.spot)
        let shown = model.spotlight.snapshot.rows[row]
        for step in steps { model.focusMoved(to: .inRow(shown.id, shown.channels[step].id)) }
        let corner = CGPoint(x: SpotlightSpace.start + CGFloat(place) * Shelves.column, y: SpotlightSpace.row)
        try await expectWholeLine(around: CGRect(origin: corner, size: SpotlightSpace.picture), model)
    }

    // MARK: - What is seen

    private enum Line { case whole, none, broken }

    private func card(isFocused: Bool) -> some View {
        TVCard(
            row: StreamRowModel(sampleStream("PixelHarbor", category: "Sandbox Worlds", viewers: 8400)),
            isFocused: isFocused, now: RunningTime.stillAt, place: "card"
        )
    }

    /// Without the menu around the page: before tvOS 27 it does not hand on that less motion is wanted here.
    private func expectWholeLine(
        around picture: CGRect, _ model: TVModel, location: SourceLocation = #_sourceLocation
    ) async throws {
        let screen = try TVScreen(
            TVFrame(model: model).disabled(true)
                .environment(\.holdsStill, true)
                .environment(\._accessibilityReduceMotion, true)
                .environment(\.pictures, await pictures(of: channels))
        )
        defer { screen.close() }
        await settle(for: 0.8)
        let seen = try Brightness(screen.window.pictureAtRest(scale: 1))
        #expect(line(around: picture, in: seen) == .whole, sourceLocation: location)
    }

    /// Looks along all four sides and in the corners: the line begins at the edge of the picture and covers none of it.
    private func line(around picture: CGRect, in seen: Brightness) -> Line {
        let corner = Tokens.Space.TV.pictureCorner.onTV
        var on: [Bool] = []
        var beside: [Bool] = []
        func look(from edge: CGPoint, out: CGVector) {
            func point(_ far: CGFloat) -> CGPoint { CGPoint(x: edge.x + out.dx * far, y: edge.y + out.dy * far) }
            on.append(seen.isWhite(at: point(Self.thickness / 2)))
            beside += [-2.5, Self.thickness + 2.5].map { seen.isWhite(at: point($0)) }
        }
        for part in stride(from: 0.1, through: 0.9, by: 0.1) {
            let across = picture.minX + picture.width * part
            let down = picture.minY + picture.height * part
            look(from: CGPoint(x: across, y: picture.minY), out: CGVector(dx: 0, dy: -1))
            look(from: CGPoint(x: across, y: picture.maxY), out: CGVector(dx: 0, dy: 1))
            look(from: CGPoint(x: picture.minX, y: down), out: CGVector(dx: -1, dy: 0))
            look(from: CGPoint(x: picture.maxX, y: down), out: CGVector(dx: 1, dy: 0))
        }
        let slant = CGFloat(0.5).squareRoot()
        for (across, down) in [(-1.0, -1.0), (1, -1), (-1, 1), (1, 1)] {
            let middle = CGPoint(
                x: picture.midX + across * (picture.width / 2 - corner),
                y: picture.midY + down * (picture.height / 2 - corner)
            )
            let out = CGVector(dx: across * slant, dy: down * slant)
            look(from: CGPoint(x: middle.x + out.dx * corner, y: middle.y + out.dy * corner), out: out)
        }
        if on.allSatisfy(\.self), !beside.contains(true) { return .whole }
        return on.contains(true) || beside.contains(true) ? .broken : .none
    }
}
