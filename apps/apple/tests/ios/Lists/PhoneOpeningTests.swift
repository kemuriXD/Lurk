import SwiftUI
import Testing
import UIKit

@testable import LurkApple

@MainActor
struct PhoneOpeningTests {
    /// By the real clock, which a busy machine can only make later.
    @Test func theAppsOpeningEndsOnItsOwnAndNotAtOnce() async throws {
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed()))
        #expect(phone.isOpening)
        let started = ContinuousClock.now
        let screen = try Screen(PhoneRoot(model: phone))
        defer { screen.close() }
        await settle(until: { !phone.isOpening }, for: 10)
        #expect(!phone.isOpening)
        #expect(ContinuousClock.now - started >= .seconds(OpeningPose.length))
    }

    @Test func playsOnceAndNotAgainAfterATurnOrAFreshStart() async throws {
        var now = ContinuousClock.now
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed()), now: { now })
        phone.openingEnded()
        let screen = try Screen(PhoneRoot(model: phone))
        defer { screen.close() }
        screen.window.frame = CGRect(x: 0, y: 0, width: 874, height: 402)
        screen.window.layoutIfNeeded()
        phone.wentAway()
        now += .seconds(3600)
        phone.cameBack()
        #expect(!phone.isOpening)
    }

    @Test func nothingCanBeTouchedBeforeTheEnd() async throws {
        let feed = FakeFeed(liveState(sampleStreams(30)))
        let phone = PhoneModel(live: LiveModel(feed: feed))
        let screen = try Screen(PhoneRoot(model: phone))
        defer { screen.close() }
        await settle(until: { (try? screen.list()) != nil }, for: 10)
        let list = try screen.list()
        let touched = { () -> Bool in
            let view = screen.window.hitTest(CGPoint(x: 200, y: 400), with: nil)
            return view?.isDescendant(of: list) ?? false
        }
        try #require(phone.isOpening)
        #expect(!touched())
        phone.openingEnded()
        await settle(until: touched, for: 10)
        #expect(touched())
    }

    @Test func theListsStayUpright() {
        let delegate = PhoneDelegate()
        #expect(delegate.application(.shared, supportedInterfaceOrientationsFor: nil) == .portrait)
    }
}
