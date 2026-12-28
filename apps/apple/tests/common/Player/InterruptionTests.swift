import AVFoundation
import Testing
import UIKit

@testable import LurkApple

extension LurkPlayerTests {
    /// Calls, headphones and the screen.
    @MainActor
    final class Interruptions: PlayerStage {
        private func post(_ name: Notification.Name, _ info: [AnyHashable: Any]) {
            NotificationCenter.default.post(name: name, object: AVAudioSession.sharedInstance(), userInfo: info)
        }

        private func beginInterruption() {
            post(
                AVAudioSession.interruptionNotification,
                [AVAudioSessionInterruptionTypeKey: AVAudioSession.InterruptionType.began.rawValue]
            )
        }

        private func endInterruption(shouldResume: Bool) {
            let options: AVAudioSession.InterruptionOptions = shouldResume ? .shouldResume : []
            post(
                AVAudioSession.interruptionNotification,
                [
                    AVAudioSessionInterruptionTypeKey: AVAudioSession.InterruptionType.ended.rawValue,
                    AVAudioSessionInterruptionOptionKey: options.rawValue,
                ]
            )
        }

        @Test func anInterruptionResumesOnlyIfItWasPlaying() async throws {
            try await loadAndPlay(1)
            beginInterruption()
            try await until("paused") { self.engine.states(of: 1).last == .PAUSED }
            #expect(player.current?.player.rate == 0)
            endInterruption(shouldResume: true)
            try await until("plays again") { self.engine.states(of: 1).last == .PLAYING }

            player.pause()
            beginInterruption()
            endInterruption(shouldResume: true)
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)
            #expect(player.current?.player.rate == 0)
            player.unload()
        }

        @Test func anInterruptionResumesOnlyWhenTheSystemSaysSo() async throws {
            try await loadAndPlay(1)
            beginInterruption()
            endInterruption(shouldResume: false)
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)

            // Neither does a later one, which began while it was paused.
            beginInterruption()
            endInterruption(shouldResume: true)
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)
            player.unload()
        }

        /// AVPlayer pauses itself for an interruption, sometimes before the notice of it comes.
        @Test func aPauseByAVPlayerItselfCountsAsThatInterruption() async throws {
            try await loadAndPlay(1)
            player.current?.player.pause()
            try await until("paused") { self.engine.states(of: 1).last == .PAUSED }
            beginInterruption()
            endInterruption(shouldResume: true)
            try await until("plays again") { self.engine.states(of: 1).last == .PLAYING }
            player.unload()
        }

        /// The player must not take that for the echo of the viewer's own pause and play on.
        @Test func anInterruptionRightAfterAQuickPlayCounts() async throws {
            try await loadAndPlay(1)
            player.pause()
            player.play()
            player.current?.player.pause()
            beginInterruption()
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)
            #expect(player.current?.player.rate == 0)
            endInterruption(shouldResume: true)
            try await until("plays again") { self.engine.states(of: 1).last == .PLAYING }
            player.unload()
        }

        @Test func aPauseDuringAnInterruptionHolds() async throws {
            try await loadAndPlay(1)
            beginInterruption()
            try await until("paused") { self.engine.states(of: 1).last == .PAUSED }
            player.pause()
            endInterruption(shouldResume: true)
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)
            player.unload()
        }

        @Test func unpluggedHeadphonesPauseItForGood() async throws {
            try await loadAndPlay(1)
            post(
                AVAudioSession.routeChangeNotification,
                [AVAudioSessionRouteChangeReasonKey: AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue]
            )
            try await until("paused") { self.engine.states(of: 1).last == .PAUSED }
            beginInterruption()
            endInterruption(shouldResume: true)
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)
            player.unload()
        }

        @Test func theScreenStaysOnOnlyWhilePlaying() async throws {
            let app = UIApplication.shared
            await load(1, .silent)
            #expect(!app.isIdleTimerDisabled)
            engine.channels[1]?.mood = .onAir
            try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
            #expect(app.isIdleTimerDisabled)
            player.pause()
            #expect(!app.isIdleTimerDisabled)
            player.play()
            try await until("plays again") { self.engine.states(of: 1).last == .PLAYING }
            #expect(app.isIdleTimerDisabled)
            player.unload()
            #expect(!app.isIdleTimerDisabled)
        }
    }
}
