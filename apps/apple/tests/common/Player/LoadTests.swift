import AVFoundation
import Testing
import UIKit

@testable import LurkApple

extension LurkPlayerTests {
    /// How one stream takes over from another.
    @MainActor
    final class Loads: PlayerStage {
        @Test func aStreamBuffersAndThenPlays() async throws {
            try await loadAndPlay(1)
            #expect(engine.states(of: 1) == [.BUFFERING, .PLAYING])
            #expect(player.current?.player.isMuted == false)
            player.unload()
        }

        @Test func anOldLoadIsIgnored() async throws {
            try await loadAndPlay(1)
            let old = try #require(player.current)
            try await loadAndPlay(2)
            let reported = engine.states(of: 1)

            NotificationCenter.default.post(name: AVPlayerItem.didPlayToEndTimeNotification, object: old.item)
            NotificationCenter.default.post(name: AVPlayerItem.playbackStalledNotification, object: old.item)
            old.player.play()
            try await aMoment()

            #expect(engine.states(of: 1) == reported)
            #expect(engine.stalls.isEmpty)
            #expect(engine.states(of: 2) == [.BUFFERING, .PLAYING])
            player.unload()
        }

        /// The first one never had a picture, so there is nothing to keep.
        @Test func aLoadThatIsReplacedBeforeItPlaysIsDropped() async throws {
            await load(1, .silent)
            let first = try #require(player.current)
            try await loadAndPlay(2)
            engine.channels[1]?.mood = .onAir
            try await aMoment()

            #expect(player.previous == nil)
            #expect(first.player.currentItem == nil)
            #expect(engine.states(of: 1) == [.BUFFERING])
            player.unload()
        }

        @Test func theOldPictureStaysUntilTheNewIsReady() async throws {
            try await loadAndPlay(1)
            let old = try #require(player.current)
            try await until("a picture") { old.layer.isReadyForDisplay }

            await load(2, .silent)
            let new = try #require(player.current)
            try await aMoment()
            #expect(player.previous === old)
            #expect(player.screen.layer.sublayers == [new.layer, old.layer])
            #expect(old.player.timeControlStatus == .playing)
            #expect(!old.player.isMuted)
            #expect(new.player.isMuted)
            #expect(engine.states(of: 2) == [.BUFFERING])

            engine.channels[2]?.mood = .onAir
            try await until("the new one plays") { self.engine.states(of: 2).last == .PLAYING }
            #expect(new.layer.isReadyForDisplay)
            #expect(player.previous == nil)
            #expect(player.screen.layer.sublayers == [new.layer])
            #expect(old.player.currentItem == nil)
            #expect(!new.player.isMuted)
            #expect(engine.states(of: 2) == [.BUFFERING, .PLAYING])
            player.unload()
        }

        /// Play after a long pause is a new load. The old picture stays, but goes on neither now nor with another play.
        @Test func aPausedPictureStandsStillUntilTheNewIsReady() async throws {
            try await loadAndPlay(1)
            let old = try #require(player.current)
            try await until("a picture") { old.layer.isReadyForDisplay }
            player.pause()

            await load(2, .silent)
            player.play()
            try await aMoment()
            #expect(player.previous === old)
            #expect(old.player.rate == 0)
            #expect(player.current?.player.isMuted == true)

            engine.channels[2]?.mood = .onAir
            try await until("the new one plays") { self.engine.states(of: 2).last == .PLAYING }
            #expect(player.previous == nil)
            #expect(player.current?.player.isMuted == false)
            player.unload()
        }

        @Test(arguments: [0, 100, 400])
        func unloadWhileLoadingNeverPlays(afterMilliseconds wait: Int) async throws {
            await load(1, wait == 0 ? .silent : .onAir)
            let stream = try #require(player.current)
            try await Task.sleep(for: .milliseconds(wait))
            let reported = engine.states.count
            player.unload()
            engine.channels[1]?.mood = .onAir
            try await aMoment()

            #expect(player.current == nil)
            #expect(stream.player.rate == 0)
            #expect(stream.player.currentItem == nil)
            #expect(engine.states.count == reported)
            #expect(!UIApplication.shared.isIdleTimerDisabled)
        }
    }
}
