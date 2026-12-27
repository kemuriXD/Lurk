import AVFoundation
import Testing
import UIKit

@testable import LurkApple

extension LurkPlayerTests {
    /// Ends and failures.
    @MainActor
    final class Ends: PlayerStage {
        @Test func aFailedPlaylistIsANetworkFailure() async throws {
            await load(1, .unreachable)
            try await until("failed") { self.engine.states(of: 1).last != .BUFFERING }
            #expect(engine.states(of: 1) == [.BUFFERING, .NETWORK_FAILED])
            player.play()
            player.pause()
            try await aMoment()
            #expect(engine.states(of: 1) == [.BUFFERING, .NETWORK_FAILED])
            player.unload()
        }

        @Test func somethingThatIsNoPlaylistIsANetworkFailure() async throws {
            await load(1, .nonsense)
            try await until("failed") { self.engine.states(of: 1).last != .BUFFERING }
            #expect(engine.states(of: 1) == [.BUFFERING, .NETWORK_FAILED])
            #expect(lines.last?.contains("no playlist") == true, "\(lines)")
            player.unload()
        }

        @Test func aFormatThatCannotPlayIsAStreamFailure() async throws {
            await load(1, .unplayable)
            try await until("failed") { self.engine.states(of: 1).last != .BUFFERING }
            #expect(engine.states(of: 1) == [.BUFFERING, .STREAM_FAILED])
            player.unload()
        }

        /// Reported as a pause, the stream would come back paused after the reconnect.
        @Test func losingTheNetworkIsNotAPause() async throws {
            try await loadAndPlay(1)
            engine.channels[1]?.mood = .unreachable
            try await until("stops") { self.engine.states(of: 1).last != .PLAYING }
            try await aMoment()
            let states = engine.states(of: 1)
            #expect(!states.contains(.PAUSED) && !states.contains(.STREAM_FAILED), "\(states)")
            player.unload()
        }

        @Test func aFailureSilencesTheOldPictureToo() async throws {
            try await loadAndPlay(1)
            let old = try #require(player.current)
            await load(2, .unreachable)
            try await until("failed") { self.engine.states(of: 2).last == .NETWORK_FAILED }
            #expect(old.player.rate == 0)
            #expect(!UIApplication.shared.isIdleTimerDisabled)
            player.unload()
        }

        @Test func theEndIsNotAPause() async throws {
            try await loadAndPlay(1)
            engine.channels[1]?.mood = .over
            try await until("ended") { self.engine.states(of: 1).last == .ENDED }
            try await aMoment()
            #expect(!engine.states(of: 1).contains(.PAUSED))
            #expect(engine.states(of: 1).last == .ENDED)
            #expect(!UIApplication.shared.isIdleTimerDisabled)
            player.unload()
        }

        @Test func aDryStreamStallsAndBuffers() async throws {
            try await loadAndPlay(1)
            engine.channels[1]?.mood = .stuck
            try await until("waits") { self.engine.states(of: 1).last == .BUFFERING }
            try await until("stalled") { self.engine.stalls == [1] }
            #expect(!UIApplication.shared.isIdleTimerDisabled)
            player.unload()
        }
    }
}
