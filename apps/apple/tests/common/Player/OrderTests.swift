import AVFoundation
import Testing

@testable import LurkApple

extension LurkPlayerTests {
    /// Play and pause, by the viewer or by a button of the system.
    @MainActor
    final class Orders: PlayerStage {
        @Test func aStreamLoadedPausedWaitsForPlay() async throws {
            await load(1, play: false)
            try await until("loaded") { self.player.current?.item.status == .readyToPlay }
            try await aMoment()
            // AVPlayer is paused before its first play as well, and that is no news.
            #expect(engine.states.isEmpty)

            player.play()
            try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
            player.unload()
        }

        @Test func aPauseWhileLoadingHolds() async throws {
            await load(1, .silent)
            player.pause()
            #expect(engine.states(of: 1) == [.BUFFERING, .PAUSED])
            engine.channels[1]?.mood = .onAir
            try await aMoment()
            #expect(engine.states(of: 1) == [.BUFFERING, .PAUSED])
            #expect(player.current?.player.rate == 0)
            player.unload()
        }

        @Test func aLatePlayingNeverUndoesAPause() async throws {
            try await loadAndPlay(1)
            player.pause()
            player.play()
            player.pause()
            // AVPlayer may still carry out the play, on a busy machine more than a second later. The pause comes after.
            try await untilItStays("is paused") {
                self.engine.states(of: 1).last == .PAUSED && self.player.current?.player.timeControlStatus == .paused
            }
            #expect(player.current?.player.rate == 0)
            player.unload()
        }

        /// AVPlayer reports a pause once more a little later. After a quick play that looks as if the system had paused
        /// it.
        @Test func aQuickPauseAndPlayGoesOnPlaying() async throws {
            try await loadAndPlay(1)
            for wait in 0..<40 {
                player.pause()
                try await Task.sleep(for: .milliseconds(wait))
                player.play()
                try await until("plays again after \(wait) ms") { self.engine.states(of: 1).last == .PLAYING }
            }
            #expect(engine.states(of: 1).filter { $0 == .PAUSED }.count == 40)
            player.unload()
        }

        /// On a busy machine that report comes later than the player waits. Here it waits for nothing, so all do.
        @Test func aPauseReportedTooLateIsNoPauseByTheSystem() async throws {
            patience = .zero
            try await loadAndPlay(1)
            for wait in 0..<20 {
                player.pause()
                try await Task.sleep(for: .milliseconds(wait))
                player.play()
                try await until("plays again after \(wait) ms") { self.engine.states(of: 1).last == .PLAYING }
            }
            #expect(engine.states(of: 1).filter { $0 == .PAUSED }.count == 20)
            player.unload()
        }

        /// Of two quick pauses the second is repeated after AVPlayer has been seen playing, because of the first play.
        @Test func twoQuickPausesAndPlaysGoOnPlaying() async throws {
            patience = .zero
            for wait in 0..<20 {
                let id = Int32(wait + 1)
                try await loadAndPlay(id)
                for _ in 0..<2 {
                    player.pause()
                    try await Task.sleep(for: .milliseconds(wait * 2))
                    player.play()
                    try await Task.sleep(for: .milliseconds(wait * 2))
                }
                try await Task.sleep(for: .milliseconds(300))
                // A busy machine may still be loading by then. One that has been paused stays so.
                try await until("plays after \(wait * 2) ms") { self.engine.states(of: id).last == .PLAYING }
            }
            player.unload()
        }

        /// Nor does a quick play excuse a pause that comes long after it.
        @Test func aPauseByTheSystemSomeTimeAfterAQuickPlayCounts() async throws {
            try await loadAndPlay(1)
            player.pause()
            player.play()
            try await Task.sleep(for: .milliseconds(2500))
            player.current?.player.pause()
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)
            #expect(player.current?.player.rate == 0)
            player.unload()
        }

        /// Even before AVPlayer has carried out a quick play, a pause that stays is one by the system.
        @Test func aPlayThatTheSystemRefusesEndsPaused() async throws {
            try await loadAndPlay(1)
            let stream = try #require(player.current)
            let refusal = stream.player.observe(\.timeControlStatus) { player, _ in
                if player.timeControlStatus != .paused { DispatchQueue.main.async { player.pause() } }
            }
            player.pause()
            player.play()
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)
            #expect(stream.player.rate == 0)
            refusal.invalidate()
            player.unload()
        }

        /// And the other way round.
        @Test func aQuickPlayAndPauseStaysPaused() async throws {
            try await loadAndPlay(1)
            player.pause()
            for wait in 0..<40 {
                player.play()
                try await Task.sleep(for: .milliseconds(wait))
                player.pause()
                let count = engine.states.count
                try await Task.sleep(for: .milliseconds(80))
                #expect(engine.states.count == count, "after \(wait) ms: \(engine.states.suffix(4))")
            }
            player.unload()
        }

        /// Not even if AVPlayer repeats the play so late that it looks as if the system had started it.
        @Test func aPlayReportedTooLateLeavesItPaused() async throws {
            patience = .zero
            for wait in 0..<20 {
                let id = Int32(wait + 1)
                try await loadAndPlay(id)
                player.pause()
                // Twice, so that one is left when the echo of the first pause is over.
                player.play()
                player.play()
                try await Task.sleep(for: .milliseconds(wait * 4))
                player.pause()
                try await Task.sleep(for: .milliseconds(300))
                // A busy machine reports it later. A play that was taken for the system's would stay.
                try await until("is paused after \(wait * 4) ms") { self.engine.states(of: id).last == .PAUSED }
                #expect(player.current?.player.rate == 0, "after \(wait * 4) ms")
            }
            player.unload()
        }

        /// Such as picture in picture, which has a button of its own.
        @Test func whatTheSystemStartsCounts() async throws {
            try await loadAndPlay(1)
            player.pause()
            player.current?.player.play()
            try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
            try await aMoment()
            #expect(engine.states(of: 1).last == .PLAYING)
            player.unload()
        }

        @Test func anOrderThatChangesNothingIsAnsweredToo() async throws {
            try await loadAndPlay(1)
            player.play()
            player.pause()
            player.pause()
            #expect(engine.states(of: 1) == [.BUFFERING, .PLAYING, .PLAYING, .PAUSED, .PAUSED])
            player.unload()
        }
    }
}
