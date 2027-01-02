import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// Each signed-off frame of what opens over chat, about people and messages that nobody wrote.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on iOS 27.2 only"), .serialized)
struct ChatPanelPictures {
    private typealias Sample = SampleChat

    private static let wren: Sample.Person = {
        var wren = Sample.wren
        wren.badges = ["gem", "crown"]
        wren.role = "subscriber"
        return wren
    }()
    private let author = ChatAuthorModel(Sample.author(Self.wren))
    private static let now = RunningTime.stillAt.timeIntervalSince1970

    private static func line(_ id: String, _ minute: Int, _ pieces: [Sample.Piece]) -> Sample.Row {
        Sample.row(id, wren, pieces, minute: minute)
    }

    private static let written: [Sample.Row] = [
        line("5", 42, [Sample.text("let him cook")]),
        line("4", 40, [Sample.text("keeper is staring "), Sample.emote("moon-5")]),
        line("3", 31, [Sample.emote("gem"), Sample.text(" "), Sample.emote("gem")]),
        line("2", 12, [Sample.text("first time here, is this the last round of the cup?")]),
        line("1", 3, [Sample.text("hello everybody")]),
    ]

    private static let kept = Sample.history(
        .READY,
        [
            (now, written), (now - 86400 * 9, [line("k2", -300, [Sample.text("what a pass")])]),
            (now - 86400 * 400, [line("k1", -900, [Sample.text("great save "), Sample.emote("crown-5")])]),
        ])

    // MARK: Upright

    @Test func person() async throws {
        try await upright("I48-person", .person(author), Sample.person(Self.wren, Self.written))
        try await upright("I48-hidden", .person(author), Sample.person(Self.wren, isHidden: true))
        try await upright("I48-light", .person(author), Sample.person(Self.wren, Self.written), light: true)
        try await upright("I48-solid", .person(author), Sample.person(Self.wren, Self.written), look: .solid)
        try await upright(
            "I48-large-text", .person(author), Sample.person(Self.wren, Self.written), textSize: .accessibility2)
    }

    @Test func history() async throws {
        func picture(_ name: String, _ history: Lurk.feature.chat.ChatHistory) async throws {
            try await upright(name, .history(author), Sample.person(Self.wren, Self.written, history: history))
        }
        try await picture("I63-history", Self.kept)
        try await picture("I64-loading", Sample.history(.LOADING))
        try await picture("I65-nothing", Sample.history(.READY))
        try await picture("I66-cant-load", Sample.history(.CANT_LOAD))
        try await picture("no-match", Sample.history(.READY, search: "goal", hasMore: true))
    }

    @Test func emote() async throws {
        try await upright("I49-emote", .emote(ChatEmoteModel(Sample.emote("gem"))))
        try await upright("I49-wide", .emote(ChatEmoteModel(Sample.emote("crown-5", width: 75))))
    }

    @Test func settings() async throws {
        try await upright("I55-settings", .settings)
        try await upright("I55-light", .settings, light: true)
        try await upright("I55-large-text", .settings, textSize: .accessibility2)
        try await upright("I61-highlights", .highlights)
    }

    // MARK: Sideways

    @Test func besideThePicture() async throws {
        try await sideways("IS26-person", .person(author), Sample.person(Self.wren, Self.written))
        try await sideways("IS27-emote", .emote(ChatEmoteModel(Sample.emote("gem"))))
        try await sideways("IS28-settings", .settings)
        try await sideways("IS29-highlights", .highlights)
        try await sideways("IS34-history", .history(author), Sample.person(Self.wren, history: Self.kept))
        try await sideways("IS37-nothing", .history(author), Sample.person(Self.wren, history: Sample.history()))
    }

    @Test func overThePicture() async throws {
        try await sideways("I349-settings", .settings, place: .OVER)
        try await sideways("I352-person", .person(author), Sample.person(Self.wren, Self.written), place: .OVER)
    }

    @Test func onASmallPhone() async throws {
        let small = CGSize(width: 667, height: 375)
        try await sideways("Z30-person", .person(author), Sample.person(Self.wren, Self.written), size: small)
        try await sideways("Z31-settings", .settings, size: small)
    }

    private func upright(
        _ name: String, _ panel: ChatPanel, _ person: Lurk.feature.chat.ChatPerson? = nil, look: GlassLook? = nil,
        light: Bool = false, textSize: DynamicTypeSize = .large, testName: String = #function
    ) async throws {
        let page = try await ChatPhone(look: look, light: light, textSize: textSize)
        defer { page.close() }
        try await compare(page, name, panel, person, testName)
    }

    private func sideways(
        _ name: String, _ panel: ChatPanel, _ person: Lurk.feature.chat.ChatPerson? = nil,
        place: Lurk.core.model.SidewaysChat = .BESIDE, size: CGSize = WatchPage.sideways, testName: String = #function
    ) async throws {
        let page = try await ChatPhone(size: size, sideways: place)
        defer { page.close() }
        await page.play()
        try await compare(page, name, panel, person, testName)
    }

    private func compare(
        _ page: ChatPhone, _ name: String, _ panel: ChatPanel, _ person: Lurk.feature.chat.ChatPerson?,
        _ testName: String
    ) async throws {
        await page.show(Sample.state(ChatPictures.usual))
        if case let .history(author) = panel { page.phone.chat.panels.open(.person(author)) }
        page.phone.chat.panels.open(panel)
        page.chat.push(person)
        await settle(until: { page.phone.chat.panels.person != nil || person == nil })
        await settle(for: 0.8)
        await page.screen.rest()
        page.screen.compare(name, testName: testName)
    }
}
