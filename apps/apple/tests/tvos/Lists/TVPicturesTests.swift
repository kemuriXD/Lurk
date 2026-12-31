import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Each signed-off frame of the TV lists, with channels that no one has.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on tvOS 27.2 only"), .serialized)
struct TVPictures {
    /// Over the page it opens into, each named after its place in the movement.
    @Test(arguments: openingMoments) func opening(moment: Int) async throws {
        let pose = OpeningPose(at: Double(moment) / 1000)
        try await page(liveState(channels), openingPicture("T1", moment), opening: pose)
    }

    @Test func liveChannels() async throws {
        try await page(liveState(channels), "T3-live")
    }

    @Test func scrolledOneRow() async throws {
        try await page(liveState(channels), "T4-scrolled") { $0.focusMoved(to: .card($0.browse.grid.ids[3])) }
    }

    @Test func loading() async throws {
        try await page(liveState(page: Browse.LivePage.Loading.shared), "T6-loading")
    }

    @Test func oneServiceDown() async throws {
        let twitch = channels.filter { $0.channel.platform == .TWITCH }
        try await page(liveState(twitch, page: Browse.LivePage.Channels(notResponding: .KICK)), "T7-kick-down")
    }

    @Test func tryAgainWithTheFocus() async throws {
        let twitch = channels.filter { $0.channel.platform == .TWITCH }
        try await page(liveState(twitch, page: Browse.LivePage.Channels(notResponding: .KICK)), "try-again") {
            $0.focusMoved(to: .tryAgain)
        }
    }

    @Test func liveChannelsWithTheFocus() async throws {
        try await page(liveState(channels), "live-channels-focused") { $0.focusMoved(to: .liveChannels) }
    }

    @Test func offline() async throws {
        try await page(liveState(page: Browse.LivePage.Offline.shared), "T8-offline")
    }

    @Test func nothingLive() async throws {
        let quiet = Browse.LivePage.Quiet(on: .KICK, instead: .TWITCH)
        try await page(liveState(filter: .KICK, page: quiet), "T9-quiet")
    }

    @Test func bothServicesDown() async throws {
        try await page(liveState(page: Browse.LivePage.NotResponding(platform: nil)), "both-down")
    }

    @Test func followingSignedOut() async throws {
        try await page(liveState(channels), "T10-following") {
            $0.open(.following)
            $0.focusMoved(to: .browse)
        }
    }

    @Test func aFilterWithTheFocus() async throws {
        try await page(liveState(channels), "filter-focused") { $0.focusMoved(to: .filter) }
    }

    /// Names in other scripts, long ones and emoji leave everything where it is.
    @Test func unusualNames() async throws {
        let names = [
            sampleStream("אורות_הנמל", category: "ארץ החולות", viewers: 8400),
            sampleStream("A_Very_Long_Name_Indeed_25", category: "A category with a name that is far too long"),
            sampleStream("🎄Tin🎄Lantern🎄", category: "🔥🔥🔥", viewers: 1_500_000),
            sampleStream("NoCategory", category: nil, viewers: 0),
        ]
        try await page(liveState(names), "unusual-names")
    }

    // MARK: - Drawing

    /// The focus is put where the picture needs it: a window of a test may not have the system's.
    private func page(
        _ state: Browse.TopLiveUiState, _ name: String, opening: OpeningPose? = nil,
        then: (TVModel) -> Void = { _ in }, testName: String = #function
    ) async throws {
        let feed = FakeFeed(state)
        let model = TVModel(feed)
        model.openingEnded()
        let following = Task { await model.browse.live.follow() }
        defer { following.cancel() }
        await settle(until: { model.wish.number > 0 })
        model.focusMoved(to: model.wish.spot)
        then(model)
        let screen = try TVScreen(
            TVFrame(model: model).disabled(true)
                .overlay { opening.map(OpeningFrame.init) }
                .environment(\.holdsStill, true)
                .environment(\.pictures, await pictures(of: channels))
        )
        defer { screen.close() }
        await settle(for: 0.8)
        screen.compare(name, testName: testName)
    }
}
