import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// What stands over a video on the TV: where it is drawn, and that it is read on a white picture. All places are those
/// of the drawing, which is half as large as the screen.
@MainActor
@Suite(.serialized)
struct TVGlassTests {
    private let stream = channel(
        "Mossback", "Night Drive", 4200, 0, title: "WINTER GIVEAWAY STREAM",
        startedAt: RunningTime.stillAt.addingTimeInterval(-13572)
    )

    private var behind: Watch.WatchUiState { watchState(stream, live: false, backToLive: true) }

    private func brightness(
        _ state: Watch.WatchUiState, on spot: WatchSpot? = nil, over colour: UIColor, look: GlassLook? = nil,
        picture name: String? = nil
    ) async throws -> Brightness {
        let video = CALayer()
        video.backgroundColor = colour.cgColor
        let screen = try await TVScreen(
            watching: stream, state, on: spot, over: video, look: look, pictures: await pictures(of: [])
        )
        defer { screen.close() }
        if let name, PictureSystem.isThisOne { screen.compare(name, testName: "readableOnWhite") }
        // In the measure of the drawing.
        let picture = try #require(screen.window.picture(scale: 1).cgImage)
        return try Brightness(UIImage(cgImage: picture, scale: 2, orientation: .up))
    }

    /// The one with the focus is white from edge to edge.
    @Test func theButtonWithTheFocusIsWhereItIsDrawn() async throws {
        let pause = try await brightness(watchState(stream), over: .black)
        try expect(pause.white(at: 486, in: 0..<170), 40...164)
        try expect(pause.whiteDown(at: 90), 460...512)
        let play = try await brightness(watchState(stream, .PAUSED, live: false), over: .black)
        try expect(play.white(at: 486, in: 0..<156), 40...150)
        let live = try await brightness(behind, on: .backToLive, over: .black)
        try expect(live.white(at: 486, in: 98..<272), 104...266)
    }

    private func expect(_ found: ClosedRange<CGFloat>?, _ drawn: ClosedRange<CGFloat>) throws {
        let found = try #require(found)
        #expect(abs(found.lowerBound - drawn.lowerBound) <= 1, "\(found)")
        #expect(abs(found.upperBound - drawn.upperBound) <= 1, "\(found)")
    }

    /// As the system draws them, and with less transparency.
    @Test(arguments: [nil, GlassLook.solid]) func readableOnWhite(look: GlassLook?) async throws {
        let isDrawn = look == nil
        let behind = try await brightness(self.behind, over: .white, look: look, picture: isDrawn ? "WS-white" : nil)
        check(behind, "name", CGRect(x: 100, y: 30, width: 90, height: 27))
        check(behind, "logo", CGRect(x: 206, y: 34, width: 32, height: 20), atLeast: 3)
        check(behind, "viewers", CGRect(x: 252, y: 34, width: 30, height: 18))
        check(behind, "title", CGRect(x: 100, y: 60, width: 192, height: 20))
        check(behind, "time", CGRect(x: 850, y: 37, width: 50, height: 20))
        check(behind, "Back to live", CGRect(x: 220, y: 475, width: 98, height: 22))
        check(behind, "Switch", CGRect(x: 542, y: 460, width: 52, height: 52), atLeast: 3)
        let others = Array(channels.dropFirst(3).prefix(4))
        let tiles = try await brightness(
            watchState(stream, switching: true, switchTo: others), over: .white, look: look,
            picture: isDrawn ? "WS-white-tiles" : nil
        )
        check(tiles, "Switch to", CGRect(x: 40, y: 423, width: 73, height: 21))
        check(tiles, "name of a tile", CGRect(x: 317, y: 464, width: 100, height: 19))
        check(tiles, "category of a tile", CGRect(x: 317, y: 483, width: 100, height: 17))
    }

    private func check(_ picture: Brightness, _ name: String, _ place: CGRect, atLeast wanted: Double = 4.5) {
        let contrast = picture.contrast(in: place)
        print("contrast \(name): \((contrast * 10).rounded() / 10)")
        #expect(contrast >= wanted, "\(name)")
    }
}
