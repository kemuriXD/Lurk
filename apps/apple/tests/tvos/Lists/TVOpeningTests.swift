import Foundation
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

@MainActor
struct TVOpeningTests {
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
