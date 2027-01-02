import LurkShared
import Testing
import UIKit

@testable import LurkApple

/// Where things stand in a row, and what it says.
struct ChatRowTests {
    private typealias Sample = SampleChat

    private func drawing(
        _ row: Sample.Row, width: CGFloat = 362 * ChatLook.unit, _ change: (inout ChatLook) -> Void = { _ in }
    ) -> ChatRowDrawing {
        var look = ChatLook()
        look.locale = Locale(identifier: "en_GB")
        look.timeZone = .gmt
        change(&look)
        return ChatRowDrawing(ChatRowModel(row), ChatTools(look, width: width))
    }

    private func hit(_ row: ChatRowDrawing, _ isWanted: (ChatHit) -> Bool) -> CGRect? {
        row.hits.first { isWanted($0.hit) }?.frame
    }

    #if os(iOS)
        @Test func aLineIsAsHighAsItIsDrawn() {
            #expect(drawing(Sample.row("1", Sample.tofu, [Sample.text("still in it")])).height == 21)
            #expect(drawing(Sample.row("1", Sample.tofu, [Sample.emote("ball")])).height == 28)
            let gift = Sample.row("1", nil, heading: "oddly_june gifted 5 subs", style: .TWITCH_SUB)
            #expect((42...43).contains(drawing(gift).height))
            let notice = Sample.row("1", nil, heading: "Chat was cleared", isLine: true)
            #expect((18...19).contains(drawing(notice).height))
        }

        @Test func largeTextMakesAllOfItLarger() {
            let row = Sample.row("1", Sample.pinto, [Sample.text("still in it "), Sample.emote("ball")])
            let usual = drawing(row)
            let large = drawing(row) {
                $0.text = .largest
                $0.emotes = .largest
            }
            #expect(large.tools.text.pointSize == 21)
            #expect(large.height > usual.height * 1.25)
            #expect(large.spots[0].frame.width == 22)
            let largest = drawing(row) { $0.system = 3 }
            #expect(largest.tools.text.pointSize == 48)
            #expect(largest.spots.allSatisfy { $0.frame.maxX <= 363 })
        }
    #endif

    @Test func subsThatAreGivenAwayHaveAGift() {
        func icon(_ heading: String, _ style: Sample.Style) -> [IconName] {
            drawing(Sample.row("1", nil, heading: heading, style: style)).icons.map(\.name)
        }
        #expect(icon("oddly_june gifted 5 subs", .TWITCH_SUB) == [.gift])
        #expect(icon("oddly_june gifted a sub to pinto", .KICK_SUB) == [.gift])
        #expect(icon("gifted_june subscribed for 12 months", .TWITCH_SUB) == [.star])
    }

    @Test func whatIsInARowStandsSideBySide() throws {
        let row = drawing(
            Sample.row("1", Sample.pinto, [Sample.text("look "), Sample.emote("ball", width: 60), Sample.text(" wow")]))
        #expect(row.spots.count == 2)
        let badge = row.spots[0].frame
        let emote = row.spots[1].frame
        let name = try #require(hit(row) { if case .person = $0 { true } else { false } })
        #expect(badge.maxX < name.minX && name.maxX < emote.minX)
        #expect(abs(badge.midY - emote.midY) <= 1)
        #expect(emote.width == 60 * ChatLook.unit)
        #expect(emote.minY >= 0 && emote.maxY <= row.height)
    }

    @Test func aLongMessageGoesOnInTheNextLine() {
        let words = Array(repeating: "goal", count: 60).joined(separator: " ")
        let row = drawing(Sample.row("1", Sample.tofu, [Sample.text(words)]))
        #expect(row.height > 4 * 21 * ChatLook.unit)
        // One word without an end is broken, and nothing stands outside the row.
        let word = drawing(Sample.row("1", Sample.tofu, [Sample.text(String(repeating: "a", count: 400))]))
        #expect(word.height > 4 * 21 * ChatLook.unit)
        #expect(word.area.maxX <= 362 * ChatLook.unit + 4)
    }

    @Test func anEmoteWiderThanTheRowIsMadeSmaller() {
        let row = drawing(Sample.row("1", Sample.tofu, [Sample.emote("ball", width: 900, height: 28)]))
        #expect(row.spots[0].frame.width <= 362 * ChatLook.unit)
        let high = drawing(Sample.row("1", Sample.tofu, [Sample.emote("ball", width: 28, height: 900)]))
        #expect(high.height <= 57 * ChatLook.unit)
    }

    @Test func overlaysLieOnTheEmoteBelow() {
        let over = Sample.emote("gem", width: 20, height: 20)
        let row = drawing(Sample.row("1", Sample.tofu, [Sample.emote("ball", over: [over])]))
        #expect(row.spots.count == 1)
        #expect(row.spots[0].spot.pictures.map(\.size.width) == [28 * ChatLook.unit, 20 * ChatLook.unit])
    }

    // MARK: Emotes that are asked for

    @Test func aRainbowIsInTheSheetAndAShakeOnTheLayer() {
        let model = ChatRowModel(Sample.row("1", Sample.tofu, [Sample.emote("ball")]))
        let row = ChatRowDrawing(model.with([.rainbow, .shake, .flipX]), ChatTools(ChatLook(), width: 362))
        let picture = row.spots[0].spot.pictures[0]
        #expect(picture.key.effects == .rainbow)
        #expect(picture.effects == [.shake, .flipX])
    }

    @Test func aHiddenEmoteIsBlurredUntilItIsAskedFor() {
        let message = Sample.row("1", Sample.tofu, [Sample.emote("ball", flagged: true)])
        let hidden = drawing(message)
        #expect(hidden.spots[0].spot.pictures[0].key.effects == .blurred)
        #expect(hidden.spoken == "tofu: hidden emote")
        #if os(iOS)
            #expect(hidden.area.width > 130, "It says what to do")
        #endif
        let shown = drawing(message) { $0.revealed = ["ball"] }
        #expect(shown.spots[0].spot.pictures[0].key.effects.isEmpty)
        #expect(shown.spoken == "tofu: ball")
        #expect(drawing(message) { $0.blursSensitive = false }.spots[0].spot.pictures[0].key.effects.isEmpty)
    }

    @Test func anEmoteThatMayFlashStandsStill() {
        let row = drawing(Sample.row("1", Sample.tofu, [Sample.emote("ball", flashing: true)]))
        #expect(row.spots[0].spot.pictures[0].key.effects == .still)
    }

    @Test func anUnlistedEmoteIsShownUnlessTheViewerSaysOtherwise() {
        let message = Sample.row("1", Sample.tofu, [Sample.emote("ball", unlisted: true)])
        #expect(drawing(message).spots[0].spot.pictures[0].key.effects.isEmpty)
        #expect(drawing(message) { $0.blursUnlisted = true }.spots[0].spot.pictures[0].key.effects == .blurred)
    }

    // MARK: Links

    @Test func onlyWebLinksCanBeTapped() {
        let good = drawing(Sample.row("1", Sample.tofu, [Sample.text("see "), Sample.link("lurk.example/a")]))
        #expect(hit(good) { if case .link = $0 { true } else { false } } != nil)
        let bad = Lurk.feature.chat.ChatPiece.Link(text: "here", url: "tel:110")
        let row = drawing(Sample.row("1", Sample.tofu, [bad]))
        #expect(hit(row) { if case .link = $0 { true } else { false } } == nil)
    }

    // MARK: VoiceOver

    @Test func aRowIsReadInOneGo() {
        let pieces = [Sample.text("did you see that one? "), Sample.emote("ball"), Sample.text(" "), Sample.cheer(500)]
        let message = Sample.row("1", Sample.wren, pieces, heading: "wren cheered 500 bits", style: .TWITCH_CHEER)
        #expect(drawing(message).spoken == "wren cheered 500 bits. wren: did you see that one? ball 500 bits")
        let answer = Sample.row("1", Sample.wren, [Sample.text("yes")], reply: ("pinto", "is this the last?"))
        #expect(drawing(answer).spoken == "wren, answering pinto: yes")
        let gone = Sample.row("1", Sample.wren, deleted: true)
        #expect(drawing(gone).spoken == "wren: Message deleted")
        let notice = Sample.row("1", nil, heading: "Chat was cleared", isLine: true)
        #expect(drawing(notice).spoken == "Chat was cleared")
        #expect(drawing(gone) { $0.showsTimes = true }.spoken == "wren: Message deleted, 08:00")
    }

    // MARK: Odd messages

    @Test(arguments: [
        "", " ", "\n\n\n", "\u{202E}drawkcab", "שלום עולם", "👩‍👩‍👧‍👦👩‍👩‍👧‍👦", "Z͑ͫ̓ͪ̂ͫ̽͏̴̙̤̞͉͚̯̞̠͍A̴̵̜̰͔ͫ͗͢L̠ͨͧͩ͘G̴̻͈͍͔̹̑͗̎̅͛́Ǫ̵̹̻̝̳͂̌̌͘", "\u{FFFC}\u{FFFC}",
        String(repeating: "W", count: 5000),
    ])
    func oddTextDoesNoHarm(text: String) {
        let row = drawing(Sample.row("1", Sample.tofu, [Sample.text(text)]))
        #expect(row.height > 0 && row.height.isFinite)
        #expect(row.draw() != nil)
        #expect(row.area.maxX <= 362 * ChatLook.unit + 4)
    }

    @Test func aNameStaysBeforeAMessageFromRightToLeft() throws {
        let row = drawing(Sample.row("1", Sample.tofu, [Sample.text("שלום עולם "), Sample.emote("ball")]))
        let name = try #require(hit(row) { if case .person = $0 { true } else { false } })
        #expect(name.minX < 1)
        #expect(row.spots[0].frame.minX > name.maxX)
    }

    @Test func aRowWithNothingToSayIsNothing() {
        #expect(drawing(Sample.row("1", nil)).height == 0)
    }
}
