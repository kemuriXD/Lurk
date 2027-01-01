import LurkShared
import Testing
import UIKit

@testable import LurkApple

/// Where the message that one service isn't responding stands, in the measure of the drawing. Its button has the focus,
/// so it is white from edge to edge.
@MainActor
@Suite(.serialized)
struct TVMessagePlaceTests {
    private let down = Browse.LivePage.Channels(notResponding: .KICK)

    @Test func inBrowse() async throws {
        // With a menu, system 18 opens it over the page, because nothing here takes the focus.
        let model = TVModel(FakeFeed(liveState(channels, page: down)), hasMenu: false)
        let following = await model.opened()
        defer { following.cancel() }
        await settle(until: { model.browse.failed != nil })
        try await expectButton(at: 77...111, in: model)
        // The cards begin under it.
        #expect(Tokens.Space.TV.firstRow + Tokens.Space.TV.messageRoom == 144)
    }

    @Test func inSpotlight() async throws {
        let rows = [spotlightRow(nil, channels)]
        let model = TVModel(FakeFeed(), spotlight: FakeSpotlight(spotlightState(rows, page: down)), hasMenu: false)
        model.openingEnded()
        let following = Task { await model.spotlight.follow() }
        defer { following.cancel() }
        await settle(until: { model.spotlight.failed != nil })
        model.open(.spotlight)
        model.focusMoved(to: model.wish.spot)
        try await expectButton(at: 24...58, in: model)
    }

    /// The message is 340 wide in the middle of the screen, and ends 7 after its button.
    private func expectButton(at lines: ClosedRange<CGFloat>, in model: TVModel) async throws {
        model.focusMoved(to: .tryAgain)
        let screen = try TVScreen(
            TVFrame(model: model).disabled(true)
                .environment(\.holdsStill, true)
                .environment(\.pictures, await pictures(of: channels))
        )
        defer { screen.close() }
        await settle(for: 0.8)
        let picture = try #require(screen.window.pictureAtRest(scale: 1).cgImage)
        let seen = try Brightness(UIImage(cgImage: picture, scale: 2, orientation: .up))
        let middle = (lines.lowerBound + lines.upperBound) / 2
        // Beside its words.
        let high = try #require(seen.whiteDown(at: 560, in: Int(lines.lowerBound) - 20..<Int(lines.upperBound) + 20))
        #expect(abs(high.lowerBound - lines.lowerBound) <= 1 && abs(high.upperBound - lines.upperBound) <= 1, "\(high)")
        let wide = try #require(seen.white(at: Int(middle), in: 500..<700))
        #expect(abs(wide.upperBound - 643) <= 2, "\(wide)")
    }
}
