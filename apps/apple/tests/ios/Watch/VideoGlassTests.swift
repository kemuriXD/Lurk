import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// The buttons over a video: where they are drawn, how they come and go, and that they are read on a white picture.
@MainActor
@Suite(.serialized)
struct VideoGlassTests {
    private let stream = sampleStream(startedAt: RunningTime.stillAt.addingTimeInterval(-13572))

    private func shown(
        _ state: Watch.WatchUiState, size: CGSize = WatchPage.upright, look: GlassLook? = nil, still: Bool = true
    ) async throws -> WatchPage {
        let player = LurkPlayer(engine: FakeEngine())
        let white = CALayer()
        white.contents = UIImage(data: await plainPicture(width: 160, height: 90, colour: .white))?.cgImage
        white.contentsGravity = .resizeAspect
        player.screen.put(white, behind: nil)
        let page = try await WatchPage(stream, player: player, size: size, still: still, look: look)
        await page.show(watchState(stream))
        await page.show(state)
        return page
    }

    private var behind: Watch.WatchUiState { watchState(stream, live: false, backToLive: true) }
    private var paused: Watch.WatchUiState { watchState(stream, .PAUSED, live: false) }

    /// Against what is drawn. A finger may land a little beside each.
    @Test(arguments: [
        (WatchPage.upright, ["Close stream": (34, 94), "Play": (201, 175), "Full screen": (368, 256)]),
        (WatchPage.sideways, ["Close stream": (74, 35), "Play": (437, 201), "Exit full screen": (798, 362)]),
    ])
    func theButtonsAreWhereTheyAreDrawn(size: CGSize, places: [String: (CGFloat, CGFloat)]) async throws {
        let page = try await shown(paused, size: size)
        defer { page.close() }
        for (name, place) in places {
            let frame = try page.screen.control(name).frame
            #expect(abs(frame.midX - place.0) <= 1 && abs(frame.midY - place.1) <= 1, "\(name) \(frame)")
        }
    }

    /// As the system draws them, and with less transparency.
    @Test(arguments: [WatchPage.upright, WatchPage.sideways], [nil, GlassLook.solid])
    func readableOnWhite(size: CGSize, look: GlassLook?) async throws {
        let page = try await shown(behind, size: size, look: look)
        defer { page.close() }
        let isSideways = size.width > size.height
        try check(["3:46:12", "Back to live"], in: page, atLeast: 4.5)
        try check(["Pause", "Close stream", isSideways ? "Exit full screen" : "Full screen"], in: page, atLeast: 3)
        if isSideways {
            try check([page.labels()[2]], in: page, atLeast: 4.5)
            let picture = page.screen.image()
            let logo = try #require(picture.points(in: .twitchOnDark).frame)
            #expect(abs(logo.height - 18) <= 1.5)
            let contrast = try Brightness(picture).contrast(in: logo.insetBy(dx: -6, dy: 0))
            print("contrast logo: \(contrast)")
            #expect(contrast >= 3)
        }
        if PictureSystem.isThisOne, look == nil {
            page.screen.compare(isSideways ? "IS-white" : "I339-white", testName: "readableOnWhite")
        }
        await page.show(paused)
        try check(["Play"], in: page, atLeast: 3)
        await page.show(watchState(stream, .RECONNECTING))
        try check(["Reconnecting", "Reload"], in: page, atLeast: 4.5)
        await page.show(watchState(stream, .WONT_PLAY))
        try check(
            ["This stream won't play", "Twitch is not sending a picture right now", "Try again"], in: page, atLeast: 4.5
        )
    }

    private func check(_ names: [String], in page: WatchPage, atLeast wanted: Double) throws {
        let picture = try Brightness(page.screen.image())
        for name in names {
            let contrast = picture.contrast(in: try page.screen.control(name).frame)
            print("contrast \(name): \((contrast * 10).rounded() / 10)")
            #expect(contrast >= wanted, "\(name)")
        }
    }
}
