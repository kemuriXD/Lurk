import Testing
import UIKit

@testable import LurkApple

/// Away for half an hour with nothing playing, the app starts on Browse at the top.
@MainActor
struct FreshStartTests {
    private let feed = FakeWatchFeed()

    private func back(after minutes: Int, watching view: Watch.WatchView? = nil) -> PhoneModel {
        var now = ContinuousClock.now
        let watch = WatchModel(feed: feed, player: LurkPlayer(engine: FakeEngine()))
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed()), watch: watch, now: { now })
        if let view {
            phone.live.onWatch(sampleStream())
            feed.push(watchState(sampleStream(), view))
        }
        phone.tab = .following
        phone.live.isChoosingFilter = true
        phone.wentAway()
        now += .seconds(minutes * 60)
        phone.cameBack()
        return phone
    }

    @Test func afterHalfAnHourItOpensBrowseAtTheTop() {
        let phone = back(after: 30)
        #expect(phone.tab == .browse)
        #expect(phone.live.returnsToTop == 1)
        #expect(!phone.live.isChoosingFilter)
    }

    @Test func afterTwentyNineMinutesItIsAsItWasLeft() {
        let phone = back(after: 29)
        #expect(phone.tab == .following)
        #expect(phone.live.returnsToTop == 0)
    }

    @Test func whileSomethingPlaysItStays() {
        let phone = back(after: 90, watching: .PLAYING)
        #expect(phone.tab == .following)
        #expect(phone.watch.isOpen)
        #expect(feed.asked.last == "app returned")
    }

    /// Leaving the app pauses a stream, and after half an hour nobody comes back for it.
    @Test func aPausedStreamIsClosedBeforeTheAppReturnsToIt() {
        let phone = back(after: 30, watching: .PAUSED)
        #expect(phone.tab == .browse)
        #expect(!phone.watch.isOpen)
        #expect(feed.asked == ["open PixelHarbor", "app left", "close", "app returned"])
    }

    @Test func aPausedStreamIsStillThereAfterAShortWhile() {
        let phone = back(after: 29, watching: .PAUSED)
        #expect(phone.watch.isOpen)
        #expect(feed.asked == ["open PixelHarbor", "app left", "app returned"])
    }

    @Test func theListIsNotFollowedWhileTheAppIsAway() {
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed()))
        #expect(phone.followsList)
        phone.wentAway()
        #expect(!phone.followsList)
        phone.cameBack()
        #expect(phone.followsList)
    }

    @Test func theListIsNotFollowedBehindAStream() {
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed()))
        phone.live.onWatch(sampleStream())
        #expect(!phone.followsList)
        phone.watch.close()
        #expect(phone.followsList)
    }
}
