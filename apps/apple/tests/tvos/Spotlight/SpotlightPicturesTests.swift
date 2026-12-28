import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// Each signed-off frame of Spotlight, with channels that no one has.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on tvOS 27.2 only"), .serialized)
struct SpotlightPictures {
    @Test func onWatch() async throws {
        try await page(spotlightState(rows), "S1-watch")
    }

    @Test func alongTheRow() async throws {
        try await page(spotlightState(rows, picked: channels[2]), "S2-third") { focus(2, in: $0) }
    }

    @Test func oneRowDown() async throws {
        try await page(spotlightState(rows, picked: chatting[0]), "S4-second-row") { focus(0, inRow: 1, in: $0) }
    }

    @Test func loading() async throws {
        try await page(spotlightState([], page: Browse.LivePage.Loading.shared), "S5-loading")
    }

    @Test func oneServiceDown() async throws {
        try await page(spotlightState(rows, page: Browse.LivePage.Channels(notResponding: .KICK)), "S6-kick-down")
    }

    @Test func offline() async throws {
        try await page(spotlightState([], page: Browse.LivePage.Offline.shared), "S7-offline")
    }

    @Test func nothingLive() async throws {
        try await page(spotlightState([], page: Browse.LivePage.Quiet(on: nil, instead: nil)), "quiet")
    }

    @Test func bothServicesDown() async throws {
        try await page(spotlightState([], page: Browse.LivePage.NotResponding(platform: nil)), "spotlight-both-down")
    }

    @Test func farAlongTheRow() async throws {
        try await page(spotlightState(rows, picked: channels[7]), "eighth") { focus(7, in: $0) }
    }

    @Test func menuOpen() async throws {
        try await page(spotlightState(rows), "menu") { $0.focusMoved(to: .menu(.spotlight)) }
    }

    /// The next row has not been answered yet, and has the focus.
    @Test func aRowOnItsWay() async throws {
        try await page(spotlightState([rows[0], spotlightRow("Just Chatting", [])]), "row-loading") {
            $0.focusMoved(to: .inRow("category:just chatting", nil))
        }
    }

    // MARK: - What a channel may bring

    @Test func longNames() async throws {
        let long = channel(
            "Extraordinarily_Long_Name", "A category with a name that goes on and on for as long as anyone can bear",
            1_500_000, 6000, title: "A title that says all there is to say about this stream and then a little more"
        )
        try await page(spotlightState([spotlightRow(nil, [long] + channels), rows[1]]), "long-names")
    }

    @Test func aloneWithoutPictureCategoryOrTitle() async throws {
        let bare = sampleStream("TinLantern", title: "", category: nil, viewers: 1)
        try await page(spotlightState([spotlightRow(nil, [bare])]), "alone") { focus(0, in: $0) }
    }

    @Test func otherScripts() async throws {
        let streams = [
            sampleStream("אורות_הנמל", title: "לילה טוב מהנמל", category: "ארץ החולות", viewers: 8400),
            sampleStream("🎄Tin🎄Lantern🎄", title: "🔥🔥🔥 gyjpq", category: "🔥🔥🔥", viewers: 1200),
        ]
        try await page(spotlightState([spotlightRow(nil, streams), rows[1]]), "other-scripts")
    }

    // MARK: - Drawing

    private var chatting: [Lurk.core.model.Stream] { Array(channels.reversed().prefix(6)) }

    private var rows: [Lurk.feature.browse.SpotlightRow] {
        [spotlightRow(nil, channels), spotlightRow("Just Chatting", chatting), spotlightRow("Slow Travel", [])]
    }

    private func focus(_ index: Int, inRow row: Int = 0, in model: TVModel) {
        let row = model.spotlight.snapshot.rows[row]
        model.focusMoved(to: .inRow(row.id, row.channels[index].id))
    }

    private func page(
        _ state: Spotlight, _ name: String, then: (TVModel) -> Void = { _ in }, testName: String = #function
    ) async throws {
        let model = TVModel(FakeFeed(), spotlight: FakeSpotlight(state))
        model.openingEnded()
        let following = Task { await model.spotlight.follow() }
        defer { following.cancel() }
        await settle(until: { model.spotlight.snapshot.page == LiveListPage(state.page) })
        model.open(.spotlight)
        model.focusMoved(to: model.wish.spot)
        then(model)
        let streams = state.rows.flatMap(\.streams)
        let screen = try TVScreen(
            TVFrame(model: model).disabled(true).environment(\.holdsStill, true)
                .environment(\.pictures, await pictures(of: streams))
        )
        defer { screen.close() }
        await settle(for: 0.8)
        screen.compare(name, testName: testName)
    }
}
