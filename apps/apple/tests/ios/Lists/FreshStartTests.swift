import Testing
import UIKit

@testable import LurkApple

/// Away for half an hour with nothing playing, the app starts on Browse at the top.
@MainActor
struct FreshStartTests {
    private func back(after minutes: Int, playing: Bool = false) -> PhoneModel {
        var now = ContinuousClock.now
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed()), now: { now })
        phone.isPlaying = { playing }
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
        #expect(back(after: 90, playing: true).tab == .following)
    }

    @Test func theListIsNotFollowedWhileTheAppIsAway() {
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed()))
        #expect(phone.followsList)
        phone.wentAway()
        #expect(!phone.followsList)
        phone.cameBack()
        #expect(phone.followsList)
    }
}
