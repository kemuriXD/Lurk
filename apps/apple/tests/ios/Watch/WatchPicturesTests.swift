import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Each signed-off frame of the watching screen, with a channel that no one has and one plain colour for its video.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on iOS 27.2 only"), .serialized)
struct WatchPictures {
    private struct Phone {
        var size = WatchPage.upright
        var top: CGFloat = 62
        var bottom: CGFloat = 34
        var sides: CGFloat = 0

        static let usual = Phone()
        static let small = Phone(size: CGSize(width: 375, height: 667), top: 20, bottom: 0)
        static let large = Phone(size: CGSize(width: 440, height: 956))
        static let sideways = Phone(size: WatchPage.sideways, top: 0, bottom: 20, sides: 62)
        static let smallSideways = Phone(size: CGSize(width: 667, height: 375), top: 0, bottom: 0)
    }

    private let stream = sampleStream(
        title: "🎄 CHRISTMAS GIVEAWAY STREAM! 🎄 !tactics !giveaway", viewers: 4200,
        picture: "https://pictures.example/preview.png",
        startedAt: RunningTime.stillAt.addingTimeInterval(-13572)
    )

    @Test func controlsOn() async throws {
        try await picture(watchState(stream), "I12-controls")
        try await picture(watchState(stream), "Z4-controls-small", on: .small)
        try await picture(watchState(stream), "Z6-controls-large", on: .large)
        try await picture(watchState(stream), "IS1-controls-sideways", on: .sideways)
        try await picture(watchState(stream), "Z7-controls-small-sideways", on: .smallSideways)
    }

    @Test func controlsHidden() async throws {
        try await picture(watchState(stream, controls: false), "I13-hidden")
        try await picture(watchState(stream, controls: false), "IS2-hidden-sideways", on: .sideways)
    }

    @Test func paused() async throws {
        let paused = watchState(stream, .PAUSED, live: false)
        try await picture(paused, "I14-paused")
        try await picture(paused, "IS8-paused-sideways", on: .sideways)
    }

    @Test func behind() async throws {
        let behind = watchState(stream, live: false, backToLive: true)
        try await picture(behind, "behind")
        try await picture(behind, "behind-sideways", on: .sideways)
    }

    @Test func starting() async throws {
        try await picture(watchState(stream, .STARTING), "I15-starting")
        try await picture(watchState(stream, .STARTING), "IS5-starting-sideways", on: .sideways)
    }

    @Test func reconnecting() async throws {
        try await picture(watchState(stream, .RECONNECTING), "I16-reconnecting")
        try await picture(watchState(stream, .RECONNECTING), "IS6-reconnecting-sideways", on: .sideways)
    }

    @Test func wontPlay() async throws {
        try await picture(watchState(stream, .WONT_PLAY), "I17-wont-play")
        try await picture(watchState(stream, .WONT_PLAY), "IS9-wont-play-sideways", on: .sideways)
    }

    /// The tallest message on the lowest video.
    @Test func wontPlayWithLargeText() async throws {
        try await picture(watchState(stream, .WONT_PLAY), "I17-large-text", on: .small, textSize: .accessibility5)
    }

    @Test func streamOver() async throws {
        try await picture(watchState(stream, .ENDED), "I18-over")
        try await picture(watchState(stream, .ENDED), "IS7-over-sideways", on: .sideways)
    }

    private func picture(
        _ state: Watch.WatchUiState, _ name: String, on phone: Phone = .usual, textSize: DynamicTypeSize = .large,
        testName: String = #function
    ) async throws {
        let feed = FakeWatchFeed()
        let player = LurkPlayer(engine: FakeEngine())
        let video = UIColor(red: 0.25, green: 0.45, blue: 0.2, alpha: 1)
        // As wide as a video is, with the page showing beside it, the way the player's own layer has it.
        let frame = CALayer()
        frame.contents = UIImage(data: await plainPicture(width: 160, height: 90, colour: video))?.cgImage
        frame.contentsGravity = .resizeAspect
        player.screen.put(frame, behind: nil)
        let watch = WatchModel(feed: feed, player: player)
        let model = PhoneModel(live: LiveModel(feed: FakeFeed()), watch: watch)
        model.openingEnded()
        let pictures = Pictures { _ in await plainPicture(width: 396, height: 222, colour: video) }
        if let preview = stream.thumbnailUrl.flatMap(URL.init(string:)) {
            _ = await pictures.load(preview, pixels: 396)
        }
        let root = PhoneRoot(model: model)
            .environment(\.holdsStill, true)
            .environment(\.pictures, pictures)
            .environment(\.dynamicTypeSize, textSize)
        let screen = try Screen(root, size: phone.size, top: phone.top, bottom: phone.bottom, sides: phone.sides)
        defer { screen.close() }
        model.live.onWatch(stream)
        await settle(until: { feed.isFollowed })
        // A stream has played before it pauses, breaks or ends.
        if state.view != .STARTING { feed.push(watchState(stream)) }
        await settle(until: { watch.hasPlayed }, for: state.view == .STARTING ? 0 : 2)
        feed.push(state)
        await settle(for: 0.6)
        screen.compare(name, testName: testName)
    }
}
