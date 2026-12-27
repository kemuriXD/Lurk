import Foundation
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

@MainActor
struct TVOpeningTests {
    /// The launch screen centres its picture, and so does the opening.
    @Test func theSystemsOpeningPictureShowsTheLogoInTheSamePlace() throws {
        let launch = try #require(Bundle.main.object(forInfoDictionaryKey: "UILaunchScreen") as? [String: Any])
        let name = try #require(launch["UIImageName"] as? String)
        let picture = try #require(UIImage(named: name, in: .main, compatibleWith: nil))
        #expect(picture.size == CGSize(width: Logo.side.onTV, height: Logo.side.onTV))
        #expect(Opening.lift == 0)
    }

    @Test func theListLoadsBehindTheOpeningWhichEndsOnItsOwn() async throws {
        let feed = FakeFeed(liveState(sampleStreams(3)))
        let model = TVModel(feed)
        let screen = try TVScreen(TVRoot(model: model) { EmptyPage() })
        defer { screen.close() }
        #expect(model.isOpening)
        await settle(until: { feed.isFollowed }, for: 10)
        #expect(feed.isFollowed)
        await settle(until: { !model.isOpening }, for: 20)
        #expect(!model.isOpening)
    }
}
