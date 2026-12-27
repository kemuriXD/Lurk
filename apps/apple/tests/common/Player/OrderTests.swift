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
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)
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
