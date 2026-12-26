import AVFoundation
import AVKit
import Testing
import UIKit

@testable import LurkApple

@MainActor
struct DisplayModeTests {
    @Test func theTVIsAskedForTheStreamsModeAndLeftAloneAfterwards() async throws {
        let screen = PlayerScreen()
        let window = try testWindow()
        let mode = DisplayMode(screen: screen, stay: .milliseconds(100))
        let channel = await Broadcast()
        let loader = PlaylistLoader { try await channel.playlist($0) }
        let asset = AVURLAsset(url: try #require(URL(string: Broadcast.address)))
        asset.resourceLoader.setDelegate(loader, queue: loader.queue)

        mode.ask(for: asset)
        try await until { mode.wanted != nil }
        // The picture may come to the screen later than the answer.
        window.addSubview(screen)
        #expect(window.avDisplayManager.preferredDisplayCriteria != nil)

        mode.giveBack()
        #expect(mode.wanted != nil)
        try await until { mode.wanted == nil }
        #expect(window.avDisplayManager.preferredDisplayCriteria == nil)
    }

    @Test func loadingAgainRightAwayKeepsTheMode() async throws {
        let mode = DisplayMode(screen: PlayerScreen(), stay: .milliseconds(100))
        let channel = await Broadcast()
        let loader = PlaylistLoader { try await channel.playlist($0) }
        func asset() throws -> AVURLAsset {
            let asset = AVURLAsset(url: try #require(URL(string: Broadcast.address)))
            asset.resourceLoader.setDelegate(loader, queue: loader.queue)
            return asset
        }
        mode.ask(for: try asset())
        try await until { mode.wanted != nil }
        mode.giveBack()
        mode.ask(for: try asset())
        try await Task.sleep(for: .milliseconds(400))
        #expect(mode.wanted != nil)
    }

    private func until(_ met: () -> Bool) async throws {
        let end = ContinuousClock.now + .seconds(10)
        while !met() {
            try #require(ContinuousClock.now < end)
            try await Task.sleep(for: .milliseconds(20))
        }
    }
}
