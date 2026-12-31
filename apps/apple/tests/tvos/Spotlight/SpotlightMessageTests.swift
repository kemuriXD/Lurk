import LurkShared
import Testing

@testable import LurkApple

/// The message over Spotlight that one service isn't responding.
@MainActor
struct SpotlightMessageTests {
    private let live = sampleStreams(20)
    private let chatting = (0..<20).map { sampleStream("Chat\($0)", category: "Just Chatting") }
    private let feed: FakeSpotlight
    private let model: TVModel

    init() {
        feed = FakeSpotlight(spotlightState([spotlightRow(nil, live), spotlightRow("Just Chatting", chatting)]))
        model = TVModel(FakeFeed(liveState(sampleStreams(8))), spotlight: feed, hasMenu: true)
        model.openingEnded()
    }

    private var page: SpotlightPage { model.spotlight }

    private func inLive(_ index: Int) -> TVSpot { spot("live", live[index]) }

    private func spot(_ row: String, _ stream: Lurk.core.model.Stream) -> TVSpot {
        .inRow(row, StreamRowModel(stream).id)
    }

    /// Follows the page, with the focus where it was asked for.
    private func opened() async -> Task<Void, Never> {
        model.open(.spotlight)
        let following = Task { await page.follow() }
        await settle(until: { page.snapshot.page != .loading })
        model.focusMoved(to: model.wish.spot)
        feed.forget()
        return following
    }

    private func withKickDown() -> Spotlight {
        spotlightState([spotlightRow(nil, live)], page: Browse.LivePage.Channels(notResponding: .KICK))
    }

    @Test func aMessageIsAboveWatchAndNeverTakesTheFocus() async {
        let following = await opened()
        defer { following.cancel() }
        let asked = model.wish
        #expect(!page.has(.tryAgain))
        feed.push(withKickDown())
        await settle(until: { page.failed != nil })
        #expect(model.wish == asked)
        #expect(model.canFocus(.tryAgain))
        #expect(page.above == .spot(.tryAgain))
        model.focusMoved(to: .tryAgain)
        #expect(page.above == .menu)
        #expect(model.canFocus(.watch))
        model.focusMoved(to: .watch)
        model.focusMoved(to: inLive(0))
        #expect(!model.canFocus(.tryAgain))
        #expect(page.above == .spot(.watch))
    }

    @Test func tryAgainAsksTheOneServiceAndTheFocusStays() async {
        let following = await opened()
        defer { following.cancel() }
        feed.push(withKickDown())
        await settle(until: { page.failed != nil })
        model.focusMoved(to: .tryAgain)
        let asked = model.wish
        feed.forget()
        page.tryAgain()
        #expect(feed.asked == ["retry Kick"])
        feed.push(
            spotlightState([spotlightRow(nil, chatting)], page: Browse.LivePage.Channels(notResponding: .KICK))
        )
        await settle(until: { page.snapshot.picked?.name == "Chat0" })
        #expect(model.wish == asked)
        #expect(model.focused == .tryAgain)
    }

    @Test func whenTheMessageGoesTheFocusIsOnWatch() async {
        let following = await opened()
        defer { following.cancel() }
        feed.push(withKickDown())
        await settle(until: { page.failed != nil })
        model.focusMoved(to: .tryAgain)
        feed.push(spotlightState([spotlightRow(nil, live)]))
        await settle(until: { model.isWishOpen })
        #expect(model.isWishOpen)
        #expect(model.wish.spot == .watch)
    }

    /// Nothing answered at first. The rows then come in any order.
    private func recovered(focus: TVSpot) async -> Task<Void, Never> {
        feed.push(spotlightState([], page: Browse.LivePage.NotResponding(platform: nil)))
        let following = await opened()
        #expect(model.focused == .answer)
        page.answer()
        let first = spotlightRow("Just Chatting", chatting)
        feed.push(spotlightState([first]))
        await settle(until: { model.wish.spot == .watch })
        model.focusMoved(to: .watch)
        if focus != .watch { model.focusMoved(to: focus) }
        feed.push(spotlightState([spotlightRow(nil, live), first]))
        await settle(until: { page.shelves.rows.count == 2 })
        return following
    }

    @Test func aRowThatArrivesAboveTheFirstComesIntoItsPlace() async {
        let following = await recovered(focus: .watch)
        defer { following.cancel() }
        #expect(page.shelves.current?.id == "live")
        #expect(model.focused == .watch)
        #expect(model.canFocus(.watch))
    }

    /// Otherwise the system would put it on a card above the screen.
    @Test func aRowThatArrivesWhileTheFocusIsOnItsWayLeavesWatchInReach() async {
        feed.push(spotlightState([], page: Browse.LivePage.NotResponding(platform: nil)))
        let following = await opened()
        defer { following.cancel() }
        page.answer()
        let chattingRow = spotlightRow("Just Chatting", chatting)
        feed.push(spotlightState([chattingRow]))
        await settle(until: { model.wish.spot == .watch })
        feed.push(spotlightState([spotlightRow(nil, live), chattingRow]))
        await settle(until: { page.shelves.rows.count == 2 })
        #expect(model.isWishOpen)
        #expect(model.canFocus(.watch))
        #expect(page.shelves.current?.id == "live")
    }

    @Test func aRowThatArrivesAboveTheOneInUseMovesNobody() async {
        let card = spot("category:just chatting", chatting[2])
        let following = await recovered(focus: card)
        defer { following.cancel() }
        let asked = model.wish
        #expect(page.shelves.current?.id == "category:just chatting")
        #expect(page.spot == card)
        #expect(model.focused == card)
        #expect(model.wish == asked)
    }
}
