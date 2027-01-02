import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// Each signed-off frame of chat on a phone that lies sideways, with messages that nobody wrote.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on iOS 27.2 only"), .serialized)
struct SidewaysChatPictures {
    private typealias Sample = SampleChat

    private let usual = ChatPictures.usual
    private let small = CGSize(width: 667, height: 375)

    @Test func beside() async throws {
        try await picture(Sample.state(usual), "IS3-beside")
        try await picture(Sample.state(ChatPictures.special), "IS20-highlights")
        try await picture(Sample.state(usual, .RECONNECTING), "IS24-reconnecting")
        let pinned = Sample.pin(Sample.row("p", Sample.softserve, [Sample.text("Winner takes it all. Be kind.")]))
        try await picture(Sample.state(usual, notices: [pinned]), "IS22-pin")
        try await picture(Sample.state(ChatPictures.special), "Z28-highlights-small", size: small)
        try await picture(Sample.state(usual), "IS3-light", light: true)
    }

    @Test func overThePicture() async throws {
        try await picture(Sample.state(usual), "IS4-over", place: .OVER, controls: false)
        try await picture(Sample.state(ChatPictures.special), "IS23-over-highlights", place: .OVER, controls: false)
        try await picture(Sample.state(usual), "over-controls", place: .OVER)
        try await picture(Sample.state(usual), "over-light", place: .OVER, light: true)
    }

    @Test func otherWidths() async throws {
        try await picture(Sample.state(usual), "IS31-widest", width: 393)
        try await picture(Sample.state(usual), "IS32-narrowest", width: 240)
    }

    @Test func otherLooks() async throws {
        try await picture(Sample.state(ChatPictures.special), "IS70-ios18", look: .frosted)
        try await picture(Sample.state(ChatPictures.special), "IS71-solid", look: .solid)
    }

    private func picture(
        _ state: Lurk.feature.chat.ChatUiState, _ name: String, place: Lurk.core.model.SidewaysChat = .BESIDE,
        width: Int32? = nil, controls: Bool = true, look: GlassLook? = nil, light: Bool = false,
        size: CGSize = WatchPage.sideways, testName: String = #function
    ) async throws {
        let page = try await ChatPhone(look: look, light: light, size: size, sideways: place)
        defer { page.close() }
        page.chat.choices.sidewaysWidth = width
        await page.play(controls: controls)
        await page.show(state)
        page.screen.compare(name, testName: testName)
    }
}
