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
}
