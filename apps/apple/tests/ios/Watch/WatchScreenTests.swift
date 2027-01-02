import AVFoundation
import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

@MainActor
@Suite(.serialized)
struct WatchScreenTests {
    private let stream = sampleStream()
    private let said = "PixelHarbor, Twitch, 8,400 viewers, Building a lighthouse, block by block"
    /// What comes after the channel: a chat without messages.
    private let chat = ["Sign in to chat", "Chat settings"]
    private let saidWhenOver = "PixelHarbor, Twitch, Building a lighthouse, block by block"

    @Test func aTapShowsAndHidesTheControls() async throws {
        let page = try await WatchPage()
        defer { page.close() }
        await page.show(watchState(stream))
        #expect(page.labels().contains("Pause"))
        try page.screen.press("Video")
        #expect(page.feed.asked == ["open PixelHarbor", "tap"])
        await page.show(watchState(stream, controls: false))
        #expect(page.labels() == ["Video", said, "Follow"] + chat)
        try page.screen.press("Video")
        #expect(page.feed.asked == ["open PixelHarbor", "tap", "tap"])
        await page.show(watchState(stream))
        #expect(page.labels().contains("Pause"))
    }

    /// How long they stay depends on it, and the core asks only at a press.
    @Test func turningVoiceOverOnOrOffCountsTheControlsTimeAnew() async throws {
        let page = try await WatchPage()
        defer { page.close() }
        await page.show(watchState(stream))
        for name in steppingNotices { NotificationCenter.default.post(name: name, object: nil) }
        #expect(page.feed.asked == ["open PixelHarbor", "press", "press"])
    }

    @Test(arguments: [WatchPage.upright, WatchPage.sideways])
    func theArrowLeaves(size: CGSize) async throws {
        let page = try await WatchPage(size: size)
        defer { page.close() }
        await page.show(watchState(stream))
        try page.screen.press("Close stream")
        await settle(until: { !page.phone.watch.isOpen })
        #expect(!page.phone.watch.isOpen)
        #expect(page.feed.asked.last == "close")
        await settle(until: { !page.labels().contains("Close stream") }, for: 20)
        #expect(!page.labels().contains("Close stream"))
    }

    @Test func onlyASwipeDownFarEnoughLeaves() {
        #expect(SwipeDown.leaves(CGSize(width: 0, height: 60)))
        #expect(SwipeDown.leaves(CGSize(width: 40, height: 90)))
        #expect(!SwipeDown.leaves(CGSize(width: 0, height: 30)))
        #expect(!SwipeDown.leaves(CGSize(width: 0, height: -90)))
        #expect(!SwipeDown.leaves(CGSize(width: 120, height: 60)))
    }

    @Test func theControlsSendTheirIntents() async throws {
        let page = try await WatchPage()
        defer { page.close() }
        await page.show(watchState(stream))
        try page.screen.press("Pause")
        #expect(page.feed.asked.last == "play or pause")
        await page.show(watchState(stream, .PAUSED, live: false))
        try page.screen.press("Play")
        #expect(page.feed.asked.suffix(2) == ["play or pause", "play or pause"])
        await page.show(watchState(stream, live: false, backToLive: true))
        try page.screen.press("Back to live")
        #expect(page.feed.asked.last == "back to live")
    }

    @Test(arguments: [WatchPage.upright, WatchPage.sideways])
    func reloadAndTryAgainSendTheirIntents(size: CGSize) async throws {
        let page = try await WatchPage(size: size)
        defer { page.close() }
        await page.show(watchState(stream, .RECONNECTING))
        try page.screen.press("Reload")
        #expect(page.feed.asked.last == "reload")
        await page.show(watchState(stream, .WONT_PLAY))
        try page.screen.press("Try again")
        #expect(page.feed.asked.last == "try again")
    }

    @Test func theMessageNamesTheService() async throws {
        let kick = sampleStream(kick: true)
        let page = try await WatchPage(kick)
        defer { page.close() }
        await page.show(watchState(kick, .WONT_PLAY))
        #expect(page.labels().contains("Kick is not sending a picture right now"))
    }

    @Test func voiceOverReachesEveryControlInOrder() async throws {
        let page = try await WatchPage(started)
        defer { page.close() }
        await page.show(watchState(started))
        #expect(
            page.labels() == [
                "Video", "Close stream", "Picture in picture", "Player settings", "Pause", "3:46:12", "Full screen",
                said, "Follow",
            ] + chat)
        #expect(page.screen.controls().first { $0.label == "3:46:12" }?.value == "Live")
        await page.show(watchState(started, live: false, backToLive: true))
        #expect(
            page.labels() == [
                "Video", "Close stream", "Picture in picture", "Player settings", "Pause", "3:46:12", "Back to live",
                "Full screen", said, "Follow",
            ] + chat)
        #expect(page.screen.controls().first { $0.label == "3:46:12" }?.value == "Behind live")
    }

    @Test func voiceOverReachesEveryControlInOrderSideways() async throws {
        let page = try await WatchPage(started, size: WatchPage.sideways)
        defer { page.close() }
        await page.show(watchState(started, live: false, backToLive: true))
        #expect(
            page.labels() == [
                "Video", "Close stream", said, "Picture in picture", "Player settings", "Pause", "3:46:12",
                "Back to live", "Show chat", "Exit full screen",
            ])
    }

    @Test func voiceOverReadsTheMessagesInOrder() async throws {
        let page = try await WatchPage()
        defer { page.close() }
        let top = ["Video", "Close stream", "Picture in picture", "Player settings"]
        await page.show(watchState(stream, .STARTING))
        #expect(page.labels() == top + ["Loading", said, "Follow"] + chat)
        await page.show(watchState(stream, .RECONNECTING))
        #expect(page.labels() == top + ["Reconnecting", "Reload", said, "Follow"] + chat)
        await page.show(watchState(stream, .WONT_PLAY))
        let wontPlay = ["This stream won't play", "Twitch is not sending a picture right now", "Try again"]
        #expect(page.labels() == top + wontPlay + [saidWhenOver, "Follow"] + chat)
        await page.show(watchState(stream, .ENDED))
        #expect(page.labels() == top + ["The stream has ended", "Go to channel", saidWhenOver, "Follow"] + chat)
    }

    /// Everything that can be pressed, or will be once its page is there.
    @Test(arguments: [WatchPage.upright, WatchPage.sideways])
    func everyControlTakesAFinger(size: CGSize) async throws {
        let page = try await WatchPage(started, size: size)
        defer { page.close() }
        let names: Set = [
            "Close stream", "Picture in picture", "Player settings", "Play", "Pause", "Back to live", "Full screen",
            "Exit full screen", "Follow", "Show chat", "Reload", "Try again", "Go to channel",
        ]
        var seen: Set<String> = []
        for view in [Watch.WatchView.PLAYING, .PAUSED, .RECONNECTING, .WONT_PLAY, .ENDED] {
            await page.show(watchState(started, view, backToLive: view == .PLAYING))
            for control in page.screen.controls() where names.contains(control.label) {
                seen.insert(control.label)
                #expect(control.frame.width >= 48, "\(control.label)")
                #expect(control.frame.height >= 48, "\(control.label)")
            }
        }
        let missing: Set = size.width > size.height ? ["Full screen", "Follow"] : ["Exit full screen", "Show chat"]
        #expect(seen == names.subtracting(missing))
    }

    @Test func whatComesLaterCannotBePressed() async throws {
        let page = try await WatchPage()
        defer { page.close() }
        await page.show(watchState(stream, .ENDED))
        for name in ["Picture in picture", "Player settings", "Follow", "Go to channel"] {
            let control = try #require(page.screen.controls().first { $0.label == name })
            #expect(!control.isButton)
            #expect(control.value == "Not available yet")
        }
    }

    @Test func theRunningTimeCountsOnByItself() async throws {
        let live = sampleStream(startedAt: Date.now.addingTimeInterval(-59.5))
        let page = try await WatchPage(live, still: false)
        defer { page.close() }
        await page.show(watchState(live))
        await settle(until: { page.labels().contains("0:01:01") }, for: 4)
        #expect(page.labels().contains("0:01:01"))
    }

    private var started: Lurk.core.model.Stream { sampleStream(startedAt: Self.startedAt) }

    /// The clock stands still for a page that holds still.
    private static let startedAt = RunningTime.stillAt.addingTimeInterval(-13572)
}

/// With the player itself and a made-up channel: what is opened makes no sound once it is left.
extension LurkPlayerTests {
    @MainActor
    final class LeavingWhileStarting: PlayerStage {
        private let stream = sampleStream()

        /// A page over this player, with orders carried out as the core does.
        private func page(_ mood: Broadcast.Mood = .silent, awayForLong: Bool = false) async throws -> WatchPage {
            engine.channels[1] = await Broadcast(mood)
            let feed = FakeWatchFeed()
            feed.onSend = { [player] order in
                switch order {
                case "open PixelHarbor": player.load(id: 1, address: Broadcast.address, play: true, behindLive: nil)
                case "close": player.unload()
                case "app left": player.pause()
                case "app returned" where awayForLong: player.seekToLive()
                case "app returned": player.play()
                default: break
                }
            }
            return try await WatchPage(stream, feed: feed, player: player)
        }

        @Test func leavingAStreamThatStartsMakesNoSoundAfterwards() async throws {
            let page = try await page()
            defer { page.close() }
            let loaded = try #require(player.current)
            try page.screen.press("Close stream")
            engine.channels[1]?.mood = .onAir
            try await aMoment()
            #expect(player.current == nil)
            #expect(loaded.player.rate == 0)
            #expect(!engine.states(of: 1).contains(.PLAYING))
        }

        @Test func leavingTheAppWhileAStreamStartsMakesNoSoundUntilItIsBack() async throws {
            let page = try await page()
            defer { page.close() }
            page.phone.wentAway()
            engine.channels[1]?.mood = .onAir
            try await aMoment()
            #expect(player.current?.player.rate == 0)
            #expect(!engine.states(of: 1).contains(.PLAYING))
            page.phone.cameBack()
            try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
            player.unload()
        }

        /// The core only jumps to live then. Nothing on this side may play by itself, whatever the system tells late.
        @Test func afterALongerTimeAwayNothingPlaysByItself() async throws {
            let page = try await page(.onAir, awayForLong: true)
            defer { page.close() }
            try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
            page.phone.wentAway()
            page.phone.cameBack()
            for type in [AVAudioSession.InterruptionType.began, .ended] {
                NotificationCenter.default.post(
                    name: AVAudioSession.interruptionNotification, object: AVAudioSession.sharedInstance(),
                    userInfo: [
                        AVAudioSessionInterruptionTypeKey: type.rawValue,
                        AVAudioSessionInterruptionOptionKey: AVAudioSession.InterruptionOptions.shouldResume.rawValue,
                    ]
                )
            }
            try await aMoment()
            #expect(engine.states(of: 1).last == .PAUSED)
            #expect(player.current?.player.rate == 0)
            player.unload()
        }
    }
}
