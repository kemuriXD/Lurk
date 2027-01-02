import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// Each signed-off frame of chat on a phone held upright, with messages that nobody wrote.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on iOS 27.2 only"), .serialized)
struct ChatPictures {
    private typealias Sample = SampleChat
    private typealias Row = Sample.Row

    private static let longWords = "first time here, is this the last round of the cup?"
    private static let usual: [Row] = [
        Sample.row("1", Sample.wren, [Sample.text("keeper is staring "), Sample.emote("moon-5")]),
        Sample.row("2", Sample.pinto, [Sample.text(longWords)]),
        Sample.row("3", Sample.dashh, [Sample.emote("ball-9"), Sample.text(" "), Sample.emote("ball-9")]),
        Sample.row("4", Sample.maple, [Sample.text("top corner "), Sample.emote("crown-5", width: 75)]),
        Sample.row("5", Sample.june, [Sample.emote("moon-5")]),
        Sample.row("6", Sample.tofu, [Sample.text("still in it "), Sample.emote("gem")]),
        Sample.row("7", Sample.bram, [Sample.emote("ball-9")]),
        Sample.row("8", Sample.wren, [Sample.text("let him cook")]),
    ]
    private static let end = RunningTime.stillAt.timeIntervalSince1970

    private static let special: [Row] = [
        Sample.row(
            "a", Sample.wren, [Sample.me("@you"), Sample.text(" did you see that one?")],
            heading: "wren mentioned you", style: .MENTION),
        Sample.row("b", nil, heading: "oddly_june gifted 5 subs", style: .TWITCH_SUB),
        Sample.row(
            "c", Sample.tofu, [Sample.cheer(500), Sample.text(" for the next save")],
            heading: "tofu cheered 500 bits", style: .TWITCH_CHEER),
        Sample.row("d", Sample.maple, [Sample.text("table is on "), Sample.link("lurk.example/cup")]),
        Sample.row("e", Sample.softserve, [Sample.text("yes, winner takes it")], reply: ("pinto", longWords)),
        Sample.row("f", Sample.bram, deleted: true),
        Sample.row("g", Sample.tofu, [Sample.text("still in it "), Sample.emote("gem", flagged: true)]),
    ]

    @Test func messages() async throws {
        try await picture(Sample.state(Self.usual), "I30-messages")
        try await picture(Sample.state(Self.special), "I33-special")
    }

    @Test func scrolledUp() async throws {
        let page = try await ChatPhone()
        defer { page.close() }
        let many = (0..<5).flatMap { turn in
            Self.usual.map { row in Sample.row("\(turn)-\(row.id)", Sample.wren, row.pieces) }
        }
        await page.show(Sample.state(many))
        let list = try #require(page.list)
        list.list.contentOffset.y = 300
        list.scrolled()
        let new = (0..<12).map { Sample.row("new\($0)", Sample.tofu, [Sample.text("great save")]) }
        await page.show(Sample.state(many + new))
        await settle(until: { page.labels().contains("12 new messages") })
        page.screen.compare("I34-new-messages", testName: #function)
    }

    @Test func notices() async throws {
        let pinned = Sample.row("p", Sample.softserve, [Sample.text("Be kind. " + Self.longWords)])
        try await picture(Sample.state(Self.usual, notices: [Sample.pin(pinned)]), "I38-pin")
        try await picture(Sample.state(Self.usual, notices: [Sample.pin(pinned)]), "I348-pin-open") {
            $0.toggle($0.snapshot.notices[0])
        }
        let poll = Sample.poll(
            "Where does the next match take place?", [("North", 62), ("South", 27), ("At home", 11)],
            endsAt: Self.end + 72)
        try await picture(Sample.state(Self.usual, notices: [poll]), "I40-poll")
        let prediction = Sample.prediction("Who scores next?", [("Red", 58), ("Blue", 42)], endsAt: Self.end + 48)
        try await picture(Sample.state(Self.usual, notices: [prediction]), "I40-prediction")
        let train = Sample.train(level: 3, percent: 64, endsAt: Self.end + 130)
        try await picture(Sample.state(Self.usual, notices: [train]), "I40-train")
        try await picture(
            Sample.state(Self.usual, notices: [Sample.pin(pinned), poll, prediction, train]), "all-notices")
    }

    @Test func states() async throws {
        let rules = Lurk.feature.chat.ChatRules(
            slowSeconds: 5, followersOnlyMinutes: 0, emotesOnly: true, subscribersOnly: false)
        try await picture(Sample.state(Self.usual, rules: rules), "I41-rules")
        try await picture(Sample.state([], .JOINING), "I42-joining")
        try await picture(Sample.state(Self.usual, .RECONNECTING), "I43-reconnecting")
        try await picture(Sample.state([]), "I44-quiet")
        try await picture(Sample.state(Self.usual, sevenTvFails: true), "I45-7tv")
        try await picture(Sample.state([], .CANT_CONNECT), "cant-connect")
    }

    @Test func dismissed() async throws {
        let pinned = Sample.pin(Self.usual[1])
        let page = try await ChatPhone()
        defer { page.close() }
        await page.show(Sample.state(Self.usual, notices: [pinned]))
        page.phone.chat.dismiss(page.phone.chat.snapshot.notices[0])
        await page.show(Sample.state(Self.usual))
        page.screen.compare("I57-dismissed", testName: #function)
    }

    @Test func otherLooks() async throws {
        let state = Sample.state(Self.usual + Self.special.prefix(3), notices: [Sample.pin(Self.usual[1])])
        try await picture(state, "I30-ios18", look: .frosted)
        try await picture(state, "I30-solid", look: .solid)
        try await picture(state, "I54-light", light: true)
        try await picture(state, "I53-large-text", textSize: .accessibility2)
        try await picture(state, "small-phone", size: CGSize(width: 375, height: 667))
    }

    private func picture(
        _ state: Lurk.feature.chat.ChatUiState, _ name: String, look: GlassLook? = nil, light: Bool = false,
        textSize: DynamicTypeSize = .large, size: CGSize = WatchPage.upright, testName: String = #function,
        _ change: (ChatModel) -> Void = { _ in }
    ) async throws {
        let page = try await ChatPhone(look: look, light: light, textSize: textSize, size: size)
        defer { page.close() }
        await page.show(state)
        change(page.phone.chat)
        await page.screen.rest()
        page.screen.compare(name, testName: testName)
    }
}
