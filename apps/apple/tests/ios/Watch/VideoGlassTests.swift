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

    private var behind: Watch.WatchUiState { watchState(stream, .PAUSED, live: false, backToLive: true) }

    /// Against what is drawn. A finger may land a little beside each.
    @Test(arguments: [
        (WatchPage.upright, ["Close stream": (34, 94), "Play": (201, 175), "Full screen": (368, 256)]),
        (WatchPage.sideways, ["Close stream": (74, 35), "Play": (437, 201), "Exit full screen": (798, 362)]),
    ])
    func theButtonsAreWhereTheyAreDrawn(size: CGSize, places: [String: (CGFloat, CGFloat)]) async throws {
        let page = try await shown(behind, size: size)
        defer { page.close() }
        for (name, place) in places {
            let frame = try page.screen.control(name).frame
            #expect(abs(frame.midX - place.0) <= 1 && abs(frame.midY - place.1) <= 1, "\(name) \(frame)")
        }
    }

    @Test func theControlsComeFasterThanTheyGo() {
        #expect(ControlsFade.time(showing: true) == 0.15)
        #expect(ControlsFade.time(showing: false) == 0.25)
    }

    /// As the system draws them, and with less transparency.
    @Test(arguments: [WatchPage.upright, WatchPage.sideways], [nil, GlassLook.solid])
    func readableOnWhite(size: CGSize, look: GlassLook?) async throws {
        let page = try await shown(behind, size: size, look: look)
        defer { page.close() }
        let isSideways = size.width > size.height
        try check(["3:46:12", "Back to live"], in: page, atLeast: 4.5)
        try check(["Play", "Close stream", isSideways ? "Exit full screen" : "Full screen"], in: page, atLeast: 3)
        if isSideways { try check([page.labels()[2]], in: page, atLeast: 4.5) }
        if PictureSystem.isThisOne, look == nil {
            page.screen.compare(isSideways ? "IS-white" : "I339-white", testName: "readableOnWhite")
        }
        await page.show(watchState(stream))
        try check(["Pause"], in: page, atLeast: 3)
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

/// How bright each point of a picture is, from 0 to 1, as contrast is reckoned.
private struct Brightness {
    private var points: [Double] = []
    private let width: Int
    private let height: Int
    private let scale: CGFloat

    init(_ image: UIImage) throws {
        let picture = try #require(image.cgImage)
        width = picture.width
        height = picture.height
        scale = image.scale
        var bytes = [UInt8](repeating: 0, count: width * height * 4)
        let context = try #require(
            CGContext(
                data: &bytes, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width * 4,
                space: CGColorSpace(name: CGColorSpace.sRGB) ?? CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            )
        )
        context.draw(picture, in: CGRect(x: 0, y: 0, width: width, height: height))
        let light = (0...255).map { (byte: Int) -> Double in
            let part = Double(byte) / 255
            return part <= 0.04045 ? part / 12.92 : pow((part + 0.055) / 1.055, 2.4)
        }
        points = (0..<(width * height)).map { index in
            0.2126 * light[Int(bytes[index * 4])] + 0.7152 * light[Int(bytes[index * 4 + 1])]
                + 0.0722 * light[Int(bytes[index * 4 + 2])]
        }
    }

    /// Of the brightest there, the words or the icon, to the ground around it. Letters and icons cover less than half
    /// of their room, so the middle one of all points is ground.
    func contrast(in area: CGRect) -> Double {
        let middle = CGRect(
            x: area.midX - min(area.width, 200) / 2 + 4, y: area.midY - 10, width: min(area.width, 200) - 8, height: 20
        )
        var found: [Double] = []
        for row in Int(middle.minY * scale)..<Int(middle.maxY * scale) where (0..<height).contains(row) {
            for column in Int(middle.minX * scale)..<Int(middle.maxX * scale) where (0..<width).contains(column) {
                found.append(points[row * width + column])
            }
        }
        found.sort()
        guard let ink = found.dropLast(found.count / 200).last else { return 0 }
        return (ink + 0.05) / (found[found.count / 2] + 0.05)
    }
}
