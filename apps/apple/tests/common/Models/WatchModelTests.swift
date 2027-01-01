import Foundation
import LurkShared
import Observation
import Testing

@testable import LurkApple

@MainActor
struct WatchModelTests {
    private let feed = FakeWatchFeed()
    private let watch: WatchModel
    private let stream = sampleStream()

    init() {
        watch = WatchModel(feed: feed, player: LurkPlayer(engine: FakeEngine()))
    }

    /// Follows as the app does, for as long as `body` takes.
    private func followed(_ body: () async throws -> Void) async throws {
        let task = Task { await watch.follow() }
        await settle(until: { feed.isFollowed })
        try #require(feed.isFollowed)
        try await body()
        task.cancel()
        await settle(until: { !feed.isFollowed })
    }

    @Test func aTapShowsTheChannelAtOnce() {
        watch.open(stream)
        #expect(feed.asked == ["open PixelHarbor"])
        #expect(watch.snapshot?.channel.name == "PixelHarbor")
        #expect(watch.snapshot?.stage == .starting)
    }

    @Test func whoeverIsToldOfAStreamReadsTheNewState() async throws {
        let opened = ReadWhenTold { watch.isOpen }
        watch.open(stream)
        #expect(opened.value == true)
        try await followed {
            let stage = ReadWhenTold { watch.snapshot?.stage }
            feed.push(watchState(stream, .PAUSED))
            await settle(until: { stage.value != nil })
            #expect(stage.value == .paused)
        }
        let closed = ReadWhenTold { watch.isOpen }
        watch.close()
        #expect(closed.value == false)
    }

    @Test func itIsFollowedOnlyWhileAStreamIsOpenAndTheAppIsThere() {
        #expect(!watch.isFollowed)
        watch.open(stream)
        #expect(watch.isFollowed)
        watch.wentAway()
        #expect(!watch.isFollowed)
        watch.cameBack()
        #expect(watch.isFollowed)
        watch.close()
        #expect(!watch.isFollowed)
    }

    @Test func itShowsWhatTheCoreSays() async throws {
        watch.open(stream)
        try await followed {
            feed.push(watchState(stream, .PAUSED, live: false))
            await settle(until: { watch.snapshot?.stage == .paused })
            #expect(watch.snapshot?.stage == .paused)
            #expect(watch.snapshot?.isLive == false)
            #expect(watch.snapshot?.offersLive == false)
            #expect(watch.snapshot?.hasControlsUp == true)
            feed.push(watchState(stream, live: false, backToLive: true))
            await settle(until: { watch.snapshot?.stage == .playing })
            #expect(watch.snapshot?.isLive == false)
            #expect(watch.snapshot?.offersLive == true)
        }
    }

    /// The core takes an order over a moment after it was given.
    @Test func whatTheCoreStillSaysOfTheStreamBeforeIsLeftOut() async throws {
        feed.push(watchState(sampleStream("LowTide"), .ENDED))
        watch.open(stream)
        try await followed {
            #expect(watch.snapshot?.channel.name == "PixelHarbor")
            #expect(watch.snapshot?.stage == .starting)
            feed.push(watchState(nil, .STARTING))
            await settle(for: 0.1)
            #expect(watch.snapshot?.channel.name == "PixelHarbor")
        }
    }

    @Test func aStreamThatTheCoreHasClosedIsGone() async throws {
        watch.open(stream)
        try await followed {
            feed.push(watchState(stream))
            await settle(until: { watch.snapshot?.stage == .playing })
            feed.push(watchState(nil, .STARTING))
            await settle(until: { watch.snapshot == nil })
            #expect(watch.snapshot == nil)
        }
    }

    @Test func leavingStopsIt() {
        watch.open(stream)
        watch.close()
        #expect(watch.snapshot == nil)
        watch.close()
        #expect(feed.asked == ["open PixelHarbor", "close"])
    }

    /// On the way back to the list, only what was on the page last may lie over the preview.
    @Test func itKnowsWhetherTheVideoWasSeenLast() async throws {
        let other = sampleStream("Other")
        try await followed {
            for (view, isSeen) in [
                (Watch.WatchView.PLAYING, true), (.PAUSED, false), (.STARTING, false), (.RECONNECTING, false),
                (.ENDED, false), (.WONT_PLAY, false),
            ] {
                watch.open(stream)
                feed.push(watchState(stream, view))
                await settle(until: { watch.hasPlayed == isSeen })
                watch.close()
                #expect(watch.leftVideo == isSeen, "\(view)")
            }
            for (view, isSeen) in [(Watch.WatchView.PAUSED, true), (.RECONNECTING, true), (.ENDED, false)] {
                watch.open(stream)
                feed.push(watchState(stream))
                await settle(until: { watch.hasPlayed })
                feed.push(watchState(stream, view))
                await settle(until: { watch.snapshot?.stage == WatchStage(view) })
                watch.close()
                #expect(watch.leftVideo == isSeen, "\(view) after it had played")
            }
            // Just after a switch.
            watch.open(stream)
            feed.push(watchState(stream, switchTo: [other]))
            await settle(until: { watch.hasPlayed })
            watch.switchTo(Lurk.feature.common.getKey(other))
            watch.close()
            #expect(!watch.leftVideo)
        }
    }

    @Test func whoeverClosesItTellsThePage() async throws {
        var closed = 0
        watch.onClose = { closed += 1 }
        watch.close()
        #expect(closed == 0)
        watch.open(stream)
        watch.close()
        #expect(closed == 1)
        watch.open(stream)
        try await followed {
            feed.push(watchState(stream))
            await settle(until: { watch.snapshot?.stage == .playing })
            feed.push(watchState(nil, .STARTING))
            await settle(until: { closed == 2 })
            #expect(closed == 2)
        }
    }

    @Test func theOthersAreShownAndSwitchedToLikeAnOpenedStream() async throws {
        let others = [sampleStream("LowTide", kick: true), sampleStream("OldMill", category: nil)]
        var closed = 0
        watch.onClose = { closed += 1 }
        watch.open(stream)
        try await followed {
            feed.push(watchState(stream, switching: true, switchTo: others))
            await settle(until: { watch.snapshot?.isSwitching == true })
            let shown = try #require(watch.snapshot?.others)
            #expect(shown.map(\.name) == ["LowTide", "OldMill"])
            #expect(shown.map(\.spoken) == ["LowTide, Kick, Sandbox Worlds", "OldMill, Twitch"])
            #expect(watch.hasPlayed)

            watch.switchTo("nobody")
            watch.switchTo(shown[1].id)

            #expect(feed.asked == ["open PixelHarbor", "switch to OldMill"])
            #expect(watch.snapshot?.channel.name == "OldMill")
            #expect(watch.snapshot?.stage == .starting)
            #expect(watch.snapshot?.isSwitching == false)
            #expect(!watch.hasPlayed)
            // What is still said of the one before.
            feed.push(watchState(stream))
            await settle(for: 0.1)
            #expect(watch.snapshot?.channel.name == "OldMill")
            #expect(closed == 0)
        }
    }

    @Test func everyControlSendsItsIntent() {
        watch.open(stream)
        watch.tap()
        watch.playPause()
        watch.backToLive()
        watch.reload()
        watch.tryAgain()
        watch.press()
        watch.showSwitch(true)
        watch.showSwitch(false)
        #expect(
            feed.asked.dropFirst() == [
                "tap", "play or pause", "back to live", "reload", "try again", "press", "show the others",
                "hide the others",
            ]
        )
    }

    @Test func theAppIsLeftAndEnteredOnceEach() {
        watch.cameBack()
        #expect(feed.asked.isEmpty)
        watch.wentAway()
        watch.wentAway()
        watch.cameBack()
        watch.cameBack()
        #expect(feed.asked == ["app left", "app returned"])
    }

    @Test(arguments: [Watch.WatchView.STARTING, .PLAYING, .RECONNECTING])
    func itPlaysWhenAPictureIsThereOrOnItsWay(view: Watch.WatchView) {
        watch.open(stream)
        feed.push(watchState(stream, view))
        #expect(watch.isPlaying)
    }

    @Test(arguments: [Watch.WatchView.PAUSED, .WONT_PLAY, .ENDED])
    func itDoesNotPlayWhenPausedOrOver(view: Watch.WatchView) {
        watch.open(stream)
        feed.push(watchState(stream, view))
        #expect(!watch.isPlaying)
    }

    /// The core sends a state for its own reasons too. The page is drawn again only for what it shows.
    @Test func aStateThatChangesNothingOnThePageIsNotShownAgain() async throws {
        watch.open(stream)
        try await followed {
            feed.push(watchState(stream))
            await settle(until: { watch.snapshot?.stage == .playing })
            var changes = 0
            withObservationTracking {
                _ = watch.snapshot
                _ = watch.hasPlayed
            } onChange: {
                MainActor.assumeIsolated { changes += 1 }
            }
            for _ in 0..<20 { feed.push(watchState(sampleStream())) }
            await settle(for: 0.2)
            #expect(changes == 0)
            feed.push(watchState(stream, controls: false))
            await settle(until: { changes == 1 })
            #expect(changes == 1)
        }
    }

    @Test func aPictureCountsUntilItIsLoadedAgain() async throws {
        watch.open(stream)
        try await followed {
            #expect(!watch.hasPlayed)
            feed.push(watchState(stream))
            await settle(until: { watch.hasPlayed })
            feed.push(watchState(stream, .PAUSED))
            await settle(until: { watch.snapshot?.stage == .paused })
            #expect(watch.hasPlayed)
            feed.push(watchState(stream, .STARTING))
            await settle(until: { watch.snapshot?.stage == .starting })
            #expect(!watch.hasPlayed)
        }
    }

    @Test func theChannelIsReadOutAsOneSentence() {
        let channel = WatchedChannel(sampleStream(kick: true))
        #expect(channel.spoken == "PixelHarbor, Kick, 8,400 viewers, Building a lighthouse, block by block")
        #expect(channel.spokenWhenOver == "PixelHarbor, Kick, Building a lighthouse, block by block")
        #expect(channel.viewers == "8.4K")
        #expect(channel.startedAt == nil)
    }
}
