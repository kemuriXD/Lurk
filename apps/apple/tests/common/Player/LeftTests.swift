import AVFoundation
import Testing
import UIKit

@testable import LurkApple

extension LurkPlayerTests {
    /// The last picture of a stream that was unloaded.
    @MainActor
    final class Left: PlayerStage {
        /// A page that shows the player's picture.
        private func onPage() throws -> UIWindow {
            let window = try testWindow()
            window.isHidden = false
            window.addSubview(player.screen)
            return window
        }

        private func playOnPage(_ id: Int32) async throws -> LoadedStream {
            try await loadAndPlay(id)
            let stream = try #require(player.current)
            try await until("a picture") { stream.layer.isReadyForDisplay }
            return stream
        }

        /// The core unloads before every try to reconnect.
        @Test func itStaysWhileReconnectingUntilTheNextOneIsThere() async throws {
            let window = try onPage()
            let old = try await playOnPage(1)
            player.unload()
            #expect(old.player.timeControlStatus == .paused)
            try await aMoment()
            #expect(player.left === old && player.screen.layer.sublayers == [old.layer])

            await load(2, .unreachable)
            try await until("a failed try") { ![nil, .BUFFERING].contains(self.engine.states(of: 2).last) }
            player.unload()
            try await aMoment()
            #expect(player.left === old && player.screen.layer.sublayers == [old.layer])

            await load(3, .silent)
            let new = try #require(player.current)
            try await aMoment()
            #expect(player.screen.layer.sublayers == [new.layer, old.layer])
            engine.channels[3]?.mood = .onAir
            try await until("the next picture") { self.player.left == nil }
            #expect(new.layer.isReadyForDisplay && new.player.timeControlStatus == .playing)
            #expect(player.screen.layer.sublayers == [new.layer] && old.player.currentItem == nil)
            player.unload()
            window.isHidden = true
        }

        /// Some time after the network has gone, the layer says that it has no picture, with the last one on screen.
        @Test func itStaysThoughTheLayerSaysThereIsNone() async throws {
            let window = try onPage()
            let old = try await playOnPage(1)
            try await until("the picture is known") { old.hasPicture && self.engine.states(of: 1).last == .PLAYING }
            old.player.replaceCurrentItem(with: nil)
            try await until("the layer says so") { !old.layer.isReadyForDisplay }
            player.unload()
            try await aMoment()
            #expect(player.left === old && player.screen.layer.sublayers == [old.layer])
            player.willChange()
            #expect(player.left == nil)
            window.isHidden = true
        }

        @Test func itGoesWithThePageAndIsSilent() async throws {
            let window = try onPage()
            let old = try await playOnPage(1)
            player.unload()
            #expect(old.player.timeControlStatus == .paused && old.player.rate == 0)
            // Another page takes it over.
            player.screen.removeFromSuperview()
            window.addSubview(player.screen)
            try await aMoment()
            #expect(player.left === old)

            player.screen.removeFromSuperview()
            try await until("gone") { self.player.left == nil }
            #expect(old.player.currentItem == nil && player.screen.layer.sublayers?.isEmpty ?? true)
            window.isHidden = true
        }

        @Test func closingAStreamLeavesNothingPlaying() async throws {
            let window = try onPage()
            let feed = FakeWatchFeed()
            feed.onSend = { [player] in if $0 == "close" { player.unload() } }
            let watch = WatchModel(feed: feed, player: player)
            watch.open(sampleStream())
            let old = try await playOnPage(1)
            watch.close()
            #expect(player.current == nil && player.previous == nil)
            #expect(old.player.rate == 0 && old.player.timeControlStatus == .paused)
            player.screen.removeFromSuperview()
            try await until("gone") { self.player.left == nil }
            #expect(old.player.currentItem == nil)
            #expect(engine.states(of: 1).last == .PLAYING)
            window.isHidden = true
        }

        @Test func anotherStreamDoesNotStartUnderIt() async throws {
            let window = try onPage()
            _ = try await playOnPage(1)
            player.willChange()
            player.unload()
            #expect(player.left == nil)
            try await loadAndPlay(2)
            player.unload()
            #expect(player.left != nil)
            player.willChange()
            #expect(player.left == nil)
            window.isHidden = true
        }
    }
}
