import AVFoundation
import Testing

@testable import LurkApple

extension LurkPlayerTests {
    /// The distance from live.
    @MainActor
    final class Time: PlayerStage {
        @Test func theDelayIsTheClockMinusTheDateOnScreen() async throws {
            var readings: [Date] = []
            clock = {
                readings.append(Date())
                return readings[readings.count - 1]
            }
            let goesOnAir = Date().timeIntervalSince1970
            try await loadAndPlay(1)
            try await until("a delay") { self.engine.delays.count > 1 }
            player.unload()

            #expect(engine.delays.count == readings.count && engine.playheads.count == readings.count)
            for ((delay, playhead), reading) in zip(zip(engine.delays, engine.playheads), readings) {
                #expect(delay.id == 1 && playhead.id == 1)
                let shown = Double(playhead.epochMillis) / 1000
                // A playhead is told in whole milliseconds.
                #expect(abs(reading.timeIntervalSince1970 - shown - delay.seconds) < 0.002)
                // It starts three pieces, six seconds, from the end of a playlist that ends now. However long loading
                // takes, it is never nearer to live than that, nor at a piece from before.
                #expect(delay.seconds > 5.5)
                #expect(shown > goesOnAir - 6.5)
            }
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
