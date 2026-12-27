import LurkShared
import SnapshotTesting
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Systems draw text a little differently, so the pictures of the pages are recorded and compared on one.
enum PictureSystem {
    static var isThisOne: Bool {
        let version = ProcessInfo.processInfo.operatingSystemVersion
        return version.majorVersion == 27 && version.minorVersion == 2
    }

    /// Set where a run without the pictures must not pass.
    static var isRequired: Bool {
        ProcessInfo.processInfo.environment["LURK_PICTURES"] == "required"
    }
}

struct PictureSystemTests {
    @Test func thePicturesAreNotSkippedWhereTheyAreRequired() {
        #expect(!PictureSystem.isRequired || PictureSystem.isThisOne, "Run these tests on iOS 27.2")
    }
}

/// Each signed-off frame of the lists, with channels that no one has.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on iOS 27.2 only"), .serialized)
struct ListPictures {
    private struct Phone {
        var size = Screen.size
        var top: CGFloat = 62
        var bottom: CGFloat = 34

        static let usual = Phone()
        static let small = Phone(size: CGSize(width: 375, height: 667), top: 20, bottom: 0)
        static let large = Phone(size: CGSize(width: 440, height: 956))
    }

    @Test func opening() async throws {
        try await picture(OpeningFrame(out: 0).environment(\.holdsStill, true), "I1-opening")
    }

    @Test func facePeeksOut() async throws {
        try await picture(OpeningFrame(out: 1).environment(\.holdsStill, true), "I2-face")
    }

    @Test func liveChannels() async throws {
        try await page(liveState(channels), "I3-live")
    }

    @Test func liveChannelsOnASmallPhone() async throws {
        try await page(liveState(channels), "Z3-live-small", on: .small)
    }

    @Test func liveChannelsOnALargePhone() async throws {
        try await page(liveState(channels), "Z5-live-large", on: .large)
    }

    @Test func liveChannelsWithLargeText() async throws {
        try await page(liveState(channels), "I3-live-large-text", textSize: .xxxLarge)
    }

    @Test func liveChannelsLight() async throws {
        try await page(liveState(channels), "I19-light", light: true)
    }

    @Test func scrolledDown() async throws {
        try await page(liveState(channels), "I4-scrolled") { screen, _ in
            try await screen.scroll(to: 162)
        }
    }

    @Test func pulledToRefresh() async throws {
        try await page(liveState(channels), "I5-refresh") { _, phone in
            phone.live.pull()
        }
    }

    @Test func filterOpen() async throws {
        try await page(liveState(channels), "I6-filter") { _, phone in
            phone.live.isChoosingFilter = true
        }
    }

    @Test func loading() async throws {
        try await page(liveState(page: Browse.LivePage.Loading.shared), "I7-loading")
    }

    @Test func oneServiceDown() async throws {
        let twitch = channels.filter { $0.channel.platform == .TWITCH }
        try await page(liveState(twitch, page: Browse.LivePage.Channels(notResponding: .KICK)), "I8-kick-down")
    }

    @Test func loadingMoreFailed() async throws {
        let state = liveState(Array(channels.prefix(3)), canLoadMore: true)
        try await page(state, "load-more-failed", failedMore: [.twitch, .kick])
    }

    @Test(arguments: [("", Phone.usual), ("-small", Phone.small), ("-large", Phone.large)])
    private func offline(name: String, phone: Phone) async throws {
        try await page(liveState(page: Browse.LivePage.Offline.shared), "I9-offline" + name, on: phone)
    }

    @Test(arguments: [("", Phone.usual), ("-small", Phone.small), ("-large", Phone.large)])
    private func nothingLive(name: String, phone: Phone) async throws {
        let quiet = Browse.LivePage.Quiet(on: .KICK, instead: .TWITCH)
        try await page(liveState(filter: .KICK, page: quiet), "I10-quiet" + name, on: phone)
    }

    @Test func bothServicesDown() async throws {
        try await page(liveState(page: Browse.LivePage.NotResponding(platform: nil)), "both-down")
    }

    @Test func followingSignedOut() async throws {
        try await page(liveState(channels), "I11-following") { _, phone in
            phone.tab = .following
        }
    }

    // MARK: - The channels

    private var channels: [Lurk.core.model.Stream] {
        [
            channel("PixelHarbor", kick: true, "Building a lighthouse, block by block", "Sandbox Worlds", 8400),
            channel("MapleRoute", "[New drops] The long road north, day three of the run", "Path of Embers", 8000),
            channel("QuietComet", "🔥2x GIVEAWAY+15 TOKEN DROPS all evening with friends", "Tank Arena", 7300),
            channel("NorthOtter", "MERRY CHRISTMAS | RANK 1 climb continues, viewer games", "League of Towers", 6500),
            channel("Driftwood7", "NEW Permadeath Randomizer, everything is shuffled", "Harbour Village", 5400),
            channel("TinLantern", "🎄W STREAMER tin 🎄 RANKED all night long", "Vanguard Five", 5400),
            channel("CopperFox", "🎄 CHRISTMAS GIVEAWAY STREAM! 🎄", "Football 27", 4200),
            channel("LowTide", "MERRY CHRISMAS EVERYONE, driving around town", "City Stories", 3900),
            channel("Fernweh", "Slow morning, coffee and maps", "Just Chatting", 2100),
        ]
    }

    private func channel(
        _ name: String, kick: Bool = false, _ title: String, _ category: String, _ viewers: Int64
    ) -> Lurk.core.model.Stream {
        sampleStream(
            name, kick: kick, title: title, category: category, viewers: viewers,
            picture: "https://pictures.example/\(name).png"
        )
    }

    // MARK: - Drawing

    /// Fetched before a page is shown, so that no picture of a page depends on when they arrive.
    private func pictures() async -> Pictures {
        let hues: [String: CGFloat] = Dictionary(
            uniqueKeysWithValues: channels.enumerated().map { ($1.displayName, CGFloat($0) / 9) }
        )
        let kept = Pictures { address in
            let hue = hues[address.deletingPathExtension().lastPathComponent] ?? 0
            return await plainPicture(
                width: 396, height: 222, colour: UIColor(hue: hue, saturation: 0.45, brightness: 0.45, alpha: 1)
            )
        }
        for channel in channels {
            if let address = channel.thumbnailUrl.flatMap(URL.init(string:)) {
                _ = await kept.load(address, pixels: 396)
            }
        }
        return kept
    }

    private func page(
        _ state: Browse.TopLiveUiState, _ name: String, on phone: Phone = .usual, light: Bool = false,
        textSize: DynamicTypeSize = .large, failedMore: [Service] = [],
        then: (Screen, PhoneModel) async throws -> Void = { _, _ in }, testName: String = #function
    ) async throws {
        let feed = FakeFeed(state)
        // A state with a failed page can't be made from Swift, so it is put on the copy.
        let live = LiveModel(feed: feed, patience: .seconds(60)) { state in
            var copy = LiveSnapshot(state)
            copy.failedMore = failedMore
            return copy
        }
        let model = PhoneModel(live: live)
        model.openingEnded()
        let root = PhoneRoot(model: model)
            .environment(\.holdsStill, true)
            .environment(\.pictures, await pictures())
            .environment(\.dynamicTypeSize, textSize)
        let screen = try Screen(root, size: phone.size, top: phone.top, bottom: phone.bottom, light: light)
        defer { screen.close() }
        await settle(until: { feed.isFollowed && model.live.snapshot.rows.count == state.streams.count })
        await settle(for: 0.3)
        try await then(screen, model)
        await settle(for: 0.6)
        screen.compare(name, testName: testName)
    }

    private func picture(_ view: some View, _ name: String, testName: String = #function) async throws {
        let screen = try Screen(view)
        defer { screen.close() }
        await settle(for: 0.3)
        screen.compare(name, testName: testName)
    }
}

extension Screen {
    /// A missing picture is written and fails the run. Few pixels may differ: an icon or a badge is only a few
    /// thousandths of a page.
    func compare(_ name: String, testName: String, file: StaticString = #filePath) {
        assertSnapshot(
            of: image(), as: .image(precision: 0.9998, perceptualPrecision: 0.98, scale: 2), named: name, file: file,
            testName: testName.prefix { $0 != "(" }.description
        )
    }
}
