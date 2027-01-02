import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Each signed-off frame of the box in its starting place, with messages that nobody wrote.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on tvOS 27.2 only"), .serialized)
struct TVChatPictures {
    private typealias Sample = SampleChat

    private let stream = channel(
        "Mossback", "Night Drive", 4200, 0, title: "WINTER GIVEAWAY STREAM",
        startedAt: RunningTime.stillAt.addingTimeInterval(-13572)
    )
    private static let end = RunningTime.stillAt.timeIntervalSince1970
    private static let question = "first time here, is this the last round of the cup?"
    private static let usual: [Sample.Row] = [
        Sample.row("1", Sample.pinto, [Sample.text(question)]),
        Sample.row("2", Sample.softserve, [Sample.text("yes, winner takes it "), Sample.emote("moon-5")]),
        Sample.row("3", Sample.dashh, [Sample.emote("ball-9"), Sample.text(" "), Sample.emote("ball-9")]),
        Sample.row("4", Sample.maple, [Sample.text("top corner "), Sample.emote("crown-5", width: 75)]),
        Sample.row("5", Sample.june, [Sample.emote("moon-5")]),
        Sample.row("6", Sample.tofu, [Sample.text("still in it "), Sample.emote("gem")]),
        Sample.row("7", Sample.bram, [Sample.emote("ball-9")]),
        Sample.row("8", Sample.wren, [Sample.text("let him cook")]),
    ]

    @Test func messages() async throws {
        try await picture(Sample.state(Self.usual), "W17-open")
        try await picture(Sample.state(Self.usual), "W8-controls", controls: true, on: .chat)
    }

    @Test func cards() async throws {
        let rows = [
            Sample.row("b", nil, heading: "oddly_june gifted 5 subs", style: .TWITCH_SUB),
            Sample.row(
                "c", Sample.tofu, [Sample.text("for the next save")], heading: "tofu cheered 500 bits",
                style: .TWITCH_CHEER),
            Sample.row("e", Sample.softserve, [Sample.text("yes")], reply: ("pinto", Self.question)),
            Sample.row(
                "a", Sample.wren, [Sample.me("@you"), Sample.text(" did you see that one?")],
                heading: "wren mentioned you", style: .MENTION),
        ]
        try await picture(Sample.state(Self.usual + rows), "W20-cards")
    }

    @Test func notices() async throws {
        let poll = Sample.poll(
            "Where does the next one go?", [("Left", 58), ("Right", 31), ("Down the middle", 11)],
            endsAt: Self.end + 72)
        try await picture(Sample.state(Self.usual, notices: [poll]), "W26-poll")
        try await picture(Sample.state(Self.usual, notices: [Sample.pin(Self.usual[0])]), "W25-pin")
    }

    @Test func states() async throws {
        try await picture(Sample.state([], .JOINING), "W30-joining")
        try await picture(Sample.state(Self.usual, .RECONNECTING), "W31-reconnecting")
        try await picture(Sample.state([]), "W32-quiet")
        try await picture(Sample.state(Self.usual, sevenTvFails: true), "W33-7tv")
    }

    @Test func lessTransparency() async throws {
        try await picture(Sample.state(Self.usual), "W87-solid", look: .solid)
    }

    // MARK: Where it is

    private static func place(_ place: Lurk.core.model.ChatPlace, _ messages: Int32) -> SampleChoices {
        var choices = SampleChoices()
        choices.place = place
        choices.messages = messages
        return choices
    }

    private static func docked(_ width: Lurk.core.model.ChatWidth = .MEDIUM) -> SampleChoices {
        var choices = SampleChoices()
        choices.isDocked = true
        choices.dockedWidth = width
        return choices
    }

    @Test func places() async throws {
        let said = Sample.state(Self.usual)
        try await picture(said, "W36-left", choices: Self.place(.LEFT, 10))
        try await picture(said, "W37-bottom-right", choices: Self.place(.BOTTOM_RIGHT, 5))
        try await picture(said, "W38-top-right", choices: Self.place(.TOP_RIGHT, 5))
        try await picture(said, "W39-bottom", choices: Self.place(.BOTTOM, 3))
        try await picture(said, "W45-three", choices: Self.place(.RIGHT, 3))
        try await picture(said, "left-controls", controls: true, on: .chat, choices: Self.place(.LEFT, 10))
        try await picture(said, "bottom-controls", controls: true, on: .chat, choices: Self.place(.BOTTOM, 3))
        try await picture(said, "top-left-controls", controls: true, on: .chat, choices: Self.place(.TOP_LEFT, 5))
    }

    @Test func looks() async throws {
        var choices = SampleChoices()
        choices.isFrosted = false
        try await picture(Sample.state(Self.usual), "W92-clear", choices: choices)
        choices.background = 100
        try await picture(Sample.state(Self.usual), "W41-solid", choices: choices)
        choices = SampleChoices()
        choices.width = .WIDE
        try await picture(Sample.state(Self.usual), "W49-wide", choices: choices)
        choices.width = .MEDIUM
        choices.text = .LARGEST
        try await picture(Sample.state(Self.usual), "W48-large-text", choices: choices)
    }

    @Test func beside() async throws {
        let said = Sample.state(Self.usual)
        try await picture(said, "W88-beside", choices: Self.docked())
        try await picture(said, "W89-beside-controls", controls: true, on: .chat, choices: Self.docked())
        try await picture(
            Sample.state(Self.usual), "beside-stream-reconnecting", choices: Self.docked(), view: .RECONNECTING)
        try await picture(said, "W95-medium", controls: true, choices: Self.docked()) { $0.chat.opens(.size) }
        try await picture(said, "W96-wide", controls: true, choices: Self.docked(.WIDE)) { $0.chat.opens(.size) }
        try await picture(said, "W97-narrow", controls: true, choices: Self.docked(.NARROW)) { $0.chat.opens(.size) }
    }

    @Test func overThePicture() async throws {
        var over = Self.docked()
        over.isDockedOver = true
        let said = Sample.state(Self.usual)
        try await picture(said, "W93-over", choices: over)
        try await picture(said, "over-controls", controls: true, on: .chat, choices: over)
        try await picture(said, "W94-over-settings", controls: true, choices: over) { $0.chat.opens() }
    }

    @Test func settings() async throws {
        let said = Sample.state(Self.usual)
        try await picture(said, "W42-settings", controls: true) { $0.chat.opens() }
        try await picture(said, "W43-position", controls: true) { $0.chat.opens(.position) }
        try await picture(said, "W54-highlights", controls: true) { $0.chat.opens(.highlights) }
        try await picture(said, "W90-docked-settings", controls: true, choices: Self.docked()) { $0.chat.opens() }
        try await picture(said, "W86-solid-settings", controls: true, look: .solid) { $0.chat.opens() }
        try await picture(said, "left-settings", controls: true, choices: Self.place(.LEFT, 10)) { $0.chat.opens() }
        try await picture(said, "background", controls: true) { $0.chat.opens(.background) }
    }

    @Test func byHand() async throws {
        var free = Self.place(.FREE, 6)
        free.spot = Lurk.core.model.ChatSpot(x: 0.84, y: 0.45)
        let said = Sample.state(Self.usual)
        try await picture(said, "W44-moving", controls: true, choices: free) { $0.chat.opens(.move) }
        try await picture(said, "W47-size", controls: true, choices: Self.place(.RIGHT, 7)) { $0.chat.opens(.size) }
    }

    @Test func dismissing() async throws {
        let pin = Sample.state(Self.usual, notices: [Sample.pin(Self.usual[0])])
        try await picture(pin, "dismiss", controls: true, on: .chat) { $0.moved(.up) }
        try await picture(pin, "dismiss-low", controls: true, on: .chat, choices: Self.place(.TOP_RIGHT, 5)) {
            $0.moved(.up)
        }
    }

    private func picture(
        _ said: Lurk.feature.chat.ChatUiState, _ name: String, controls: Bool = false, on spot: WatchSpot? = nil,
        look: GlassLook? = nil, choices: SampleChoices = SampleChoices(),
        view: Watch.WatchView = .PLAYING, testName: String = #function,
        doing: @escaping (WatchRemote) -> Void = { _ in }
    ) async throws {
        let video = CAGradientLayer()
        video.colors = [
            UIColor(red: 0.62, green: 0.72, blue: 0.63, alpha: 1).cgColor,
            UIColor(red: 0.25, green: 0.42, blue: 0.31, alpha: 1).cgColor,
        ]
        let screen = try await TVScreen(
            watching: stream, watchState(stream, view, controls: controls), on: spot, over: video, look: look,
            pictures: await pictures(of: [stream]), chat: TVScreen.Chat(said: said, choices: choices, doing: doing))
        defer { screen.close() }
        screen.compare(name, testName: testName)
    }
}

extension TVChatModel {
    fileprivate func opens(_ page: TVChatPage = .settings) {
        openSettings(on: .twitch)
        let row: TVChatRow? =
            switch page {
            case .position: .position
            case .background: .background
            case .highlights: .highlights
            case .move: .byHand
            case .size: .width
            default: nil
            }
        if let row { press(row) }
    }
}
