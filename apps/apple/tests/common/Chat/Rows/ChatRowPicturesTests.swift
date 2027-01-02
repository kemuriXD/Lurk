import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Every kind of row, as it is drawn on a phone and on a TV. Nobody wrote these messages.
@MainActor
@Suite(.enabled(if: PictureSystem.isThisOne, "Skipped: the pictures are compared on 27.2 only"), .serialized)
struct ChatRowPictures {
    private typealias Sample = SampleChat

    private static func message(_ id: String, _ person: Sample.Person, _ pieces: [Sample.Piece]) -> Sample.Row {
        Sample.row(id, person, pieces)
    }

    private static let messages: [Sample.Row] = [
        message("1", Sample.pinto, [Sample.text("first time here, is this the last round of the cup?")]),
        message("2", Sample.dashh, [Sample.emote("ball-9"), Sample.text(" "), Sample.emote("ball-9")]),
        message("3", Sample.maple, [Sample.text("top corner "), Sample.emote("crown-5", width: 75)]),
        message("4", Sample.wren, [Sample.text("the table is on "), Sample.link("lurk.example/cup")]),
        Sample.row(
            "5", Sample.softserve, [Sample.text("yes, winner takes it "), Sample.emote("moon-5")],
            reply: ("pinto", "first time here, is this the last round of the cup, or does it go on after that?")),
        Sample.row("6", Sample.tofu, [Sample.text("waves at everybody")], action: true),
        Sample.row("7", Sample.bram, deleted: true),
        message("8", Sample.tofu, [Sample.text("still in it "), Sample.emote("gem", flagged: true)]),
        Sample.row("9", nil, heading: "Chat was cleared", isLine: true),
        message("10", Sample.june, [Sample.text("@nobody and "), Sample.mention("maple_"), Sample.text(" agree 😀")]),
    ]

    private static let cards: [Sample.Row] = [
        Sample.row(
            "1", Sample.wren, [Sample.me("@you"), Sample.text(" did you see that one? "), Sample.emote("ball-9")],
            heading: "wren mentioned you", style: .MENTION),
        Sample.row("2", nil, heading: "oddly_june gifted 5 subs", style: .TWITCH_SUB),
        Sample.row(
            "3", Sample.tofu, [Sample.cheer(500), Sample.text(" for the next save")], heading: "tofu cheered 500 bits",
            style: .TWITCH_CHEER),
        Sample.row("4", nil, heading: "maple_ is raiding with 240 viewers", style: .TWITCH_RAID),
        Sample.row(
            "5", Sample.pinto, [Sample.text("hello")], heading: "First message", style: .FIRST_MESSAGE),
        Sample.row("6", nil, heading: "bram is on a watch streak: 12 streams in a row", style: .TWITCH_WATCH_STREAK),
        Sample.row("7", nil, heading: "dashh donated to charity", style: .TWITCH_CHARITY),
        Sample.row("8", nil, heading: "softserve has a mod anniversary", style: .TWITCH_MOD_ANNIVERSARY),
        Sample.row("9", nil, heading: "dashh sent 100 Kicks", style: .KICKS_GIFT),
    ]

    private static func paint(
        _ name: Lurk.core.model.PaintFunction, _ stops: [(Float, UInt32)], angle: Int32 = 90, repeats: Bool = false,
        url: String? = nil, shadow: Bool = false
    ) -> Lurk.core.model.Paint {
        Lurk.core.model.Paint(
            id: "paint", name: "paint", function: name, angle: angle, repeat: repeats,
            stops: stops.map { Lurk.core.model.PaintStop(at: $0.0, argb: Int32(bitPattern: $0.1)) }, imageUrl: url,
            shadows: shadow
                ? [Lurk.core.model.PaintShadow(xOffset: 0, yOffset: 0, radius: 4, argb: Int32(bitPattern: 0xFFFF_2020))]
                : [])
    }

    private static let painted: [Sample.Row] = {
        let red: UInt32 = 0xFFFF_5050
        let blue: UInt32 = 0xFF50_A0FF
        let paints = [
            paint(.LINEAR_GRADIENT, [(0, red), (1, blue)]),
            paint(.LINEAR_GRADIENT, [(0, red), (1, blue)], angle: 180, shadow: true),
            paint(.LINEAR_GRADIENT, [(0, red), (0.1, red), (0.1, blue), (0.2, blue)], angle: 45, repeats: true),
            paint(.RADIAL_GRADIENT, [(0, 0xFFFF_FFFF), (1, blue)]),
            paint(.URL, [], url: "https://emotes.example/90x30/2/ball-6"),
        ]
        return paints.enumerated().map { index, paint in
            var person = Sample.june
            person.paint = paint
            return message("\(index)", person, [Sample.text("has a name like no other")])
        }
    }()

    @Test func messages() async throws { try await picture(Self.messages, "messages") }

    @Test func messagesByDay() async throws { try await picture(Self.messages, "messages-light") { $0.isLight = true } }

    @Test func messagesInLargeTextWithTimes() async throws {
        try await picture(Array(Self.messages.prefix(6)), "messages-large") {
            $0.text = .largest
            $0.emotes = .largest
            $0.showsTimes = true
        }
    }

    @Test func cards() async throws { try await picture(Self.cards, "cards") }
    @Test func cardsByDay() async throws { try await picture(Self.cards, "cards-light") { $0.isLight = true } }
    @Test func names() async throws { try await picture(Self.painted, "names") }

    @Test func effects() async throws {
        let all: [EmoteEffects] = [
            [], .flipX, .flipY, .rotate90, .growX, .greyscale, .sepia, .rainbow, .hyperRed, .cursed,
        ]
        let rows = all.enumerated().map { index, effects in
            ChatRowModel(Self.message("\(index)", Sample.tofu, [Sample.emote("crown-5", width: 40)])).with(effects)
        }
        try await picture(rows, "effects")
    }

    private func picture(
        _ rows: [Sample.Row], _ name: String, testName: String = #function,
        _ change: (inout ChatLook) -> Void = { _ in }
    ) async throws {
        try await picture(rows.map { ChatRowModel($0) }, name, testName: testName, change)
    }

    private func picture(
        _ rows: [ChatRowModel], _ name: String, testName: String = #function,
        _ change: (inout ChatLook) -> Void = { _ in }
    ) async throws {
        var look = ChatLook()
        look.scale = 2
        look.locale = Locale(identifier: "en_GB")
        look.timeZone = .gmt
        change(&look)
        let window = try testWindow()
        window.frame = CGRect(x: 0, y: 0, width: 402 * ChatLook.unit, height: 440 * ChatLook.unit)
        window.backgroundColor = UIColor((look.isLight ? Tokens.light : Tokens.dark).background)
        let folder = OwnFolder()
        let store = EmoteStore(files: EmoteFiles(folder: folder.url) { try SampleFiles.data($0) })
        let clock = EmoteClock(store: store, reduceMotion: false)
        clock.pause(.still, true)
        let view = ChatListView(clock: clock, margin: 20 * ChatLook.unit)
        view.edges = UIEdgeInsets(top: 12, left: 0, bottom: 16, right: 0)
        view.frame = window.bounds
        window.addSubview(view)
        window.isHidden = false
        defer { window.isHidden = true }
        view.show(rows, look)
        func isComplete(_ layer: CALayer) -> Bool {
            if let emote = layer as? EmoteLayer, emote.key != nil, emote.contents == nil { return false }
            return layer.sublayers?.allSatisfy(isComplete) ?? true
        }
        await need("the rows are there") { view.rows.count == rows.count }
        window.layoutIfNeeded()
        await need("the emotes are there") { isComplete(view.layer) }
        let system = UIDevice.current.userInterfaceIdiom == .tv ? "tv" : "phone"
        comparePicture(window.pictureAtRest(scale: 2), "\(system)-\(name)", testName: testName, file: #filePath)
    }
}
