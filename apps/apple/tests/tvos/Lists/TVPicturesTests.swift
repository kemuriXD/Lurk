import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Each signed-off frame of the TV lists, with channels that no one has.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on tvOS 27.2 only"), .serialized)
struct TVPictures {
    @Test func opening() async throws {
        try await picture(OpeningFrame(out: 0), "T1-opening")
    }

    @Test func facePeeksOut() async throws {
        try await picture(OpeningFrame(out: 1), "T2-face")
    }

    @Test func liveChannels() async throws {
        try await page(liveState(channels), "T3-live")
    }

    @Test func scrolledOneRow() async throws {
        try await page(liveState(channels), "T4-scrolled") { $0.focusMoved(to: .card($0.browse.grid.ids[4])) }
    }

    @Test func menuOpen() async throws {
        try await page(liveState(channels), "T5-menu") { $0.focusMoved(to: .menu(.browse)) }
    }

    @Test func menuOnAnotherPlace() async throws {
        try await page(liveState(channels), "menu-on-following") {
            $0.focusMoved(to: .menu(.browse))
            $0.focusMoved(to: .menu(.following))
        }
    }

    @Test func loading() async throws {
        try await page(liveState(page: Browse.LivePage.Loading.shared), "T6-loading")
    }

    @Test func oneServiceDown() async throws {
        let twitch = channels.filter { $0.channel.platform == .TWITCH }
        try await page(liveState(twitch, page: Browse.LivePage.Channels(notResponding: .KICK)), "T7-kick-down")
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
        try await page(liveState(channels), "filter-focused") { $0.focusMoved(to: .filter(.twitch)) }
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

    // MARK: - The channels

    private var channels: [Lurk.core.model.Stream] {
        [
            channel("PixelHarbor", kick: true, "Sandbox Worlds", 8400, 225),
            channel("MapleRoute", "Path of Embers", 8000, 232),
            channel("QuietComet", "Tank Arena", 7300, 436),
            channel("NorthOtter", "League of Towers", 6500, 62),
            channel("Driftwood7", "Harbour Village", 5400, 64),
            channel("TinLantern", "Vanguard Five", 5400, 345),
            channel("CopperFox", "Football 27", 4200, 226),
            channel("LowTide", "City Stories", 3900, 137),
            channel("Fernweh", "Just Chatting", 3800, 231),
            channel("SlateGull", kick: true, "Block Builders", 3700, 258),
            channel("PaperKite", "Just Chatting", 3600, 187),
            channel("OldMill", "Frontier Hunt", 3500, 245),
            channel("RustyAnchor", "Field Works", 3400, 185),
            channel("NightTram", "Night Drive", 3200, 154),
            channel("CloudBerry", "Tank Arena", 3100, 436),
            channel("WoodPigeon", "Slow Travel", 3000, 62),
            channel("SaltLamp", "Sandbox Worlds", 2900, 12),
        ]
    }

    private func channel(
        _ name: String, kick: Bool = false, _ category: String, _ viewers: Int64, _ minutes: Int
    ) -> Lurk.core.model.Stream {
        let hasFace = name != "NorthOtter"
        return sampleStream(
            name, kick: kick, category: category, viewers: viewers, picture: "https://pictures.example/\(name).png",
            startedAt: RunningTime.stillAt.addingTimeInterval(TimeInterval(-60 * minutes)),
            avatar: hasFace ? "https://pictures.example/face/\(name).png" : nil
        )
    }

    // MARK: - Drawing

    /// Fetched before a page is shown, so that no picture of a page depends on when they arrive.
    private func pictures() async -> Pictures {
        let hues = Dictionary(
            uniqueKeysWithValues: channels.enumerated().map { ($1.displayName, CGFloat($0) / 17) }
        )
        let kept = Pictures { address in
            let hue = hues[address.deletingPathExtension().lastPathComponent] ?? 0
            let light: CGFloat = address.path().contains("/face/") ? 0.7 : 0.45
            return await plainPicture(
                width: 376, height: 212, colour: UIColor(hue: hue, saturation: 0.45, brightness: light, alpha: 1)
            )
        }
        for address in channels.flatMap({ [$0.thumbnailUrl, $0.avatarUrl] }) {
            if let address = address.flatMap(URL.init(string:)) { _ = await kept.load(address, pixels: 376) }
        }
        return kept
    }

    /// The focus is put where the picture needs it: a window of a test may not have the system's.
    private func page(
        _ state: Browse.TopLiveUiState, _ name: String, then: (TVModel) -> Void = { _ in },
        testName: String = #function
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
            TVFrame(model: model).disabled(true).environment(\.holdsStill, true)
                .environment(\.pictures, await pictures())
        )
        defer { screen.close() }
        await settle(for: 0.8)
        screen.compare(name, testName: testName)
    }

    private func picture(_ view: some View, _ name: String, testName: String = #function) async throws {
        let screen = try TVScreen(view.environment(\.holdsStill, true))
        defer { screen.close() }
        await settle(for: 0.3)
        screen.compare(name, testName: testName)
    }
}
