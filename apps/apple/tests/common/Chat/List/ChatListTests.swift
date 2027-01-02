import LurkShared
import Testing
import UIKit

@testable import LurkApple

@MainActor
@Suite(.serialized)
struct ChatListTests {
    private typealias Sample = SampleChat

    private final class Told {
        var following = ChatFollowing()
        var links: [URL] = []
        var revealed: [String] = []
        var people: [String] = []
        var emotes: [String] = []
    }

    private let window: UIWindow
    private let view: ChatListView
    private let told = Told()
    private let folder = OwnFolder()
    private static let size = CGSize(width: 402 * ChatLook.unit, height: 407 * ChatLook.unit)

    init() throws {
        window = try testWindow()
        window.frame = CGRect(origin: .zero, size: Self.size)
        let store = EmoteStore(files: EmoteFiles(folder: folder.url) { try SampleFiles.data($0) })
        view = ChatListView(clock: EmoteClock(store: store, reduceMotion: false), margin: 20 * ChatLook.unit)
        view.edges = UIEdgeInsets(top: 12, left: 0, bottom: 16, right: 0)
        view.frame = window.bounds
        window.addSubview(view)
        window.isHidden = false
        view.onFollowing = { [told] in told.following = $0 }
        view.onLink = { [told] in told.links.append($0) }
        view.onReveal = { [told] in told.revealed.append($0) }
        view.onPerson = { [told] in told.people.append($0.name) }
        view.onEmote = { [told] in told.emotes.append($0.name) }
    }

    private func models(_ range: Range<Int>, text: (Int) -> String = { "message \($0)" }) -> [ChatRowModel] {
        range.map { ChatRowModel(Sample.row("m\($0)", Sample.everybody[$0 % 8], [Sample.text(text($0))])) }
    }

    private func show(_ models: [ChatRowModel], _ look: ChatLook = ChatLook()) async {
        view.show(models, look)
        await settle(until: { isShown(models, look) })
        window.layoutIfNeeded()
    }

    private func isShown(_ models: [ChatRowModel], _ look: ChatLook) -> Bool {
        view.rows.count == models.count && view.rows.last?.tools.look == look
            && zip(view.rows, models).allSatisfy { $0.model.row === $1.row }
    }

    private var atEnd: Bool {
        abs(view.list.contentOffset.y + view.list.bounds.height - view.list.contentSize.height) < 1
    }

    private func scroll(to offset: CGFloat) {
        view.list.contentOffset.y = offset
        view.scrolled()
        view.list.layoutIfNeeded()
    }

    /// Where a row stands on screen.
    private func place(_ id: String) throws -> CGFloat {
        let index = try #require(view.rows.firstIndex { $0.model.id == id })
        let cell = try #require(view.list.cellForItem(at: IndexPath(item: index, section: 0)))
        return cell.frame.minY - view.list.contentOffset.y
    }

    private var onScreen: [ChatCell] {
        view.list.visibleCells.compactMap { $0 as? ChatCell }.filter {
            !$0.isHidden && $0.frame.intersects(view.list.bounds)
        }
        .sorted { $0.frame.minY < $1.frame.minY }
    }

    @Test func aFewRowsStandAtTheBottom() async throws {
        await show(models(0..<2))
        let last = try place("m1")
        #expect(abs(last + view.rows[1].height + 16 - Self.size.height) < 1)
        #expect(onScreen.count == 2)
    }

    @Test func goesAlongWithWhatIsWritten() async {
        await show(models(0..<50))
        #expect(atEnd)
        await show(models(0..<60))
        #expect(atEnd)
        #expect(onScreen.last?.row?.model.id == "m59")
        #expect(told.following == ChatFollowing())
    }

    #if os(tvOS)
        /// Nobody can scroll there, so half a message would stay half a message.
        @Test func theOldestRowIsLeftOutWhenItDoesNotFit() async {
            func text(_ index: Int) -> String { String(repeating: "a word ", count: index * 7 % 23 + 1) }
            for count in 40..<60 {
                await show(models(0..<count, text: text))
                #expect(atEnd)
                #expect(onScreen.allSatisfy { $0.frame.minY > view.list.contentOffset.y - 1 })
                #expect(onScreen.count > 2)
            }
        }
    #endif

    @Test func aThousandAtOnceAreThereInOneStep() async {
        await show(models(0..<1000))
        #expect(atEnd)
        #expect(onScreen.last?.row?.model.id == "m999")
        #expect(onScreen.count < 40)
        #expect(onScreen.allSatisfy { $0.contentView.layer.sublayers?[1].contents != nil })
    }

    @Test func scrolledUpTheLineStaysAndNewOnesAreCounted() async throws {
        var all = models(0..<100)
        await show(all)
        scroll(to: 1000)
        #expect(!told.following.isOn)
        let read = try #require(onScreen.dropFirst().first?.row?.model.id)
        let before = try place(read)
        all += models(100..<112)
        await show(all)
        #expect(told.following == ChatFollowing(isOn: false, missed: 12))
        #expect(abs(try place(read) - before) < 0.5)
        // Old ones leave above it.
        all = Array(all.dropFirst(10))
        await show(all)
        #expect(abs(try place(read) - before) < 0.5)
        // Emotes arrive late, and a row above it grows.
        let late = Sample.row(all[3].id, Sample.tofu, [Sample.text(String(repeating: "longer ", count: 40))])
        all[3] = ChatRowModel(late)
        await show(all)
        #expect(abs(try place(read) - before) < 0.5)
        view.toEnd()
        #expect(atEnd)
        #expect(told.following == ChatFollowing())
    }

    @Test func theLineThatIsReadStaysWithOtherText() async throws {
        let all = models(0..<100)
        await show(all)
        scroll(to: 1000)
        let read = try #require(onScreen.first?.row?.model.id)
        let before = try place(read)
        var look = ChatLook()
        look.text = .largest
        await show(all, look)
        #expect(abs(try place(read) - before) < 0.5)
    }

    @Test func anotherWidthWhileRowsAreMadeLeavesNoOldOnes() async {
        view.show(models(0..<50), ChatLook())
        view.frame.size.width -= 100
        window.layoutIfNeeded()
        var widths: Set<CGFloat> = []
        await settle(until: {
            widths.formUnion(view.rows.map(\.tools.width))
            return !view.rows.isEmpty
        })
        #expect(widths == [view.bounds.width - 40 * ChatLook.unit])
        #expect(atEnd)
    }

    @Test func backAtTheBottomItGoesAlongAgain() async {
        await show(models(0..<100))
        scroll(to: 1000)
        #expect(!told.following.isOn)
        scroll(to: view.list.contentSize.height - view.list.bounds.height - 20)
        #expect(told.following == ChatFollowing())
        await show(models(0..<101))
        #expect(atEnd)
    }

    @Test func rowsWaitWhileAMenuIsOpen() async {
        await show(models(0..<50))
        view.isHeld = true
        view.show(models(0..<60), ChatLook())
        await settle(for: 0.3)
        #expect(view.rows.count == 50)
        view.show(models(0..<70), ChatLook())
        await settle(for: 0.3)
        #expect(view.rows.count == 50)
        view.isHeld = false
        #expect(view.rows.count == 70)
        #expect(atEnd)
    }

    /// VoiceOver keeps to a cell, so the same one has to go on showing the same row.
    @Test func aRowKeepsItsCellWhileOthersCome() async throws {
        await show(models(0..<50))
        let cell = try #require(onScreen.last)
        cell.accessibilityElementDidBecomeFocused()
        #expect(!told.following.isOn)
        let before = cell.frame.minY - view.list.contentOffset.y
        await show(Array(models(0..<58).dropFirst(3)))
        #expect(cell.row?.model.id == "m49")
        #expect(abs(cell.frame.minY - view.list.contentOffset.y - before) < 0.5)
    }

    @Test func voiceOverReadsRowsAndOpensTheirLinks() async throws {
        let pieces = [
            Sample.text("see "), Sample.link("lurk.example/a"), Sample.text(" "), Sample.emote("gem", flagged: true),
        ]
        await show([ChatRowModel(Sample.row("m0", Sample.tofu, pieces))])
        let cell = try #require(onScreen.first)
        #expect(cell.isAccessibilityElement)
        #expect(cell.accessibilityLabel == "tofu: see lurk.example/a hidden emote")
        let actions = try #require(cell.accessibilityCustomActions)
        #expect(actions.map(\.name) == ["About tofu", "Open lurk.example", "Show hidden emote"])
        for action in actions { _ = action.actionHandler?(action) }
        #expect(told.links.map(\.absoluteString) == ["https://lurk.example/a"])
        #expect(told.revealed == ["gem"])
    }

}

// MARK: - Fingers

extension ChatListTests {
    @Test func aTapFindsTheLinkUnderIt() async throws {
        await show(
            models(0..<30) + [
                ChatRowModel(Sample.row("m30", Sample.tofu, [Sample.text("see "), Sample.link("lurk.example/a")]))
            ])
        let row = try #require(view.rows.last)
        let link = try #require(row.hits.last).frame
        let cell = try #require(onScreen.last)
        let middle = CGPoint(x: 20 * ChatLook.unit + link.midX, y: cell.frame.minY + link.midY)
        view.hit(at: middle).map(view.choose)
        #expect(told.links.count == 1)
        view.hit(at: CGPoint(x: middle.x, y: middle.y + link.height / 2 + 5)).map(view.choose)
        #expect(told.links.count == 2, "A finger isn't that exact")
        view.hit(at: CGPoint(x: middle.x + 200, y: middle.y)).map(view.choose)
        #expect(told.links.count == 2)
    }

    @Test func aTapOnANameOrAnEmoteAsksAboutIt() async throws {
        await show([ChatRowModel(Sample.row("m0", Sample.tofu, [Sample.text("see "), Sample.emote("gem")]))])
        for hit in try #require(view.rows.last).hits { view.choose(hit.hit) }
        #expect(told.people == ["tofu"] && told.emotes == ["gem"] && told.revealed.isEmpty)
    }

    /// A sheet lies over the lower part of the list.
    @Test func onlyWholeRowsShowAboveACover() async throws {
        await show(models(0..<30))
        #expect(onScreen.last?.row?.model.id == "m29")
        view.cover = 200
        window.layoutIfNeeded()
        view.list.layoutIfNeeded()
        let last = try #require(onScreen.last)
        let end = last.frame.minY + (last.row?.height ?? 0) - view.list.contentOffset.y
        #expect(end <= 200 && end > 140)
        view.cover = nil
        window.layoutIfNeeded()
        view.list.layoutIfNeeded()
        #expect(onScreen.last?.row?.model.id == "m29")
    }

    @Test func thereIsARowUnderEveryPlaceOfTheList() async throws {
        await show(models(0..<30))
        let bottom = try #require(onScreen.last).frame.maxY
        for line in stride(from: view.list.bounds.minY + 20, to: bottom, by: 2) {
            #expect(view.list.indexPathForItem(at: CGPoint(x: 60, y: line)) != nil, "Nothing at \(line)")
        }
    }

    /// A line can't slide out from under the finger that holds it.
    @Test func nothingMovesWhileARowIsHeld() async throws {
        await show(models(0..<30))
        let before = try place("m29")
        view.isHeld = true
        view.show(models(0..<40), ChatLook())
        await settle(for: 0.4)
        #expect(try place("m29") == before)
        #expect(view.rows.count == 30)
        view.isHeld = false
        await settle(until: { view.rows.count == 40 })
        #expect(view.rows.count == 40 && atEnd)
    }

    @Test func emotesAreShownOnlyWhileTheirRowIs() async {
        let all = (0..<100).map { ChatRowModel(Sample.row("m\($0)", Sample.tofu, [Sample.emote("ball-\($0 + 2)")])) }
        await show(all)
        await settle(for: 0.2)
        let shown = onScreen.count
        func emotes(_ layer: CALayer) -> [EmoteLayer] {
            (layer.sublayers ?? []).flatMap { [$0 as? EmoteLayer].compactMap { $0 } + emotes($0) }
        }
        let used = emotes(view.layer).filter { $0.key != nil }
        #expect(used.count <= shown + 2, "\(used.count) for \(shown) rows")
    }

    /// Many steps in a row, with everything that can happen, leave the list as it would be if it were new.
    @Test func afterManyStepsItShowsWhatItShould() async {
        var dice = Dice(seed: 3)
        var all = models(0..<40)
        var next = 40
        await show(all)
        for _ in 0..<60 {
            all += models(next..<next + Int.random(in: 0...9, using: &dice))
            next += 9
            all = Array(all.suffix(60))
            if Bool.random(using: &dice) {
                let index = all.indices.randomElement(using: &dice) ?? 0
                all[index] = ChatRowModel(Sample.row(all[index].id, Sample.wren, deleted: true))
            }
            if Int.random(in: 0..<8, using: &dice) == 0 { all.remove(at: all.count / 2) }
            if Int.random(in: 0..<6, using: &dice) == 0 { scroll(to: 300) }
            if Int.random(in: 0..<6, using: &dice) == 0 { view.toEnd() }
            await show(all)
            let shown = onScreen.compactMap(\.row?.model.id)
            let first = all.firstIndex { $0.id == shown.first } ?? 0
            #expect(shown == all[first..<min(all.count, first + shown.count)].map(\.id))
            #expect(!told.following.isOn || atEnd)
        }
    }
}
