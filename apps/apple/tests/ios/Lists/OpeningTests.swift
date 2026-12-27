import SwiftUI
import Testing
import UIKit

@testable import LurkApple

@MainActor
struct OpeningTests {
    @Test func endsWithinASecond() async throws {
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed()))
        #expect(phone.isOpening)
        let started = ContinuousClock.now
        let screen = try Screen(PhoneRoot(model: phone))
        defer { screen.close() }
        await settle(until: { !phone.isOpening })
        #expect(!phone.isOpening)
        #expect(ContinuousClock.now - started < .milliseconds(1100))
        #expect(Opening.length < .seconds(1))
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

    /// The launch screen centres its picture, so the empty room under the logo puts it where the opening draws it.
    @Test func theSystemsOpeningPictureShowsTheLogoInTheSamePlace() throws {
        let launch = try #require(Bundle.main.object(forInfoDictionaryKey: "UILaunchScreen") as? [String: Any])
        let name = try #require(launch["UIImageName"] as? String)
        let picture = try #require(UIImage(named: name, in: .main, compatibleWith: nil))
        #expect(picture.size.width == Logo.side)
        #expect((Logo.side - picture.size.height) / 2 == Opening.lift)
        #expect(launch["UIColorName"] as? String == "LaunchBackground")
    }

    @Test func theListsStayUpright() {
        let delegate = PhoneDelegate()
        #expect(delegate.application(.shared, supportedInterfaceOrientationsFor: nil) == .portrait)
    }
}
