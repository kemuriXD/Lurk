import AVFoundation
import Testing

@testable import LurkApple

extension LurkPlayerTests {
    /// The distance from live.
    @MainActor
    final class Time: PlayerStage {
        @Test func theDelayIsTheClockMinusTheDateOnScreen() async throws {
            try await loadAndPlay(1)
            try await until("a delay") { self.engine.delays.count > 1 && self.engine.playheads.count > 1 }
            // It starts three pieces from the end of a playlist that ends now, and falls behind by what loading takes.
            let delay = try #require(engine.delays.last)
            #expect(delay.id == 1)
            #expect((5.5...9).contains(delay.seconds), "\(delay.seconds)")
            let playhead = try #require(engine.playheads.last)
            let behind = Date().timeIntervalSince1970 - Double(playhead.epochMillis) / 1000
            #expect(abs(behind - delay.seconds) < 1.5)
            player.unload()
        }

        @Test func aJumpToLiveGivesNoDelayUntilItIsThere() async throws {
            try await loadAndPlay(1)
            player.pause()
            try await Task.sleep(for: .seconds(3))
            let stream = try #require(player.current)
            let before = try #require(stream.dateOnScreen)

            player.seekToLive()
            #expect(stream.dateOnScreen == nil)
            try await until("there") { stream.dateOnScreen != nil }
            #expect(try #require(stream.dateOnScreen).timeIntervalSince(before) > 1.5)
            player.unload()
        }

        @Test func aDistanceFromLiveIsForThisStreamAndCanBeTakenBack() async throws {
            await load(1)
            let item = try #require(player.current?.item)
            let own = item.configuredTimeOffsetFromLive
            player.setBehindLive(seconds: 10)
            #expect(item.configuredTimeOffsetFromLive.seconds == 10)
            player.setBehindLive(seconds: nil)
            #expect(item.configuredTimeOffsetFromLive == own)
            player.unload()
        }
    }
}
