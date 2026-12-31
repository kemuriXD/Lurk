import LurkShared
import Testing

@testable import LurkApple

/// The message above the cards that one service isn't responding.
@MainActor
struct TVMessageTests {
    private let feed: FakeFeed
    private let ids: [String]

    init() {
        let streams = sampleStreams(40)
        feed = FakeFeed(liveState(streams, canLoadMore: true))
        ids = streams.map { StreamRowModel($0).id }
    }

    private func withKickDown(_ streams: [Lurk.core.model.Stream]) -> Browse.TopLiveUiState {
        liveState(streams, page: Browse.LivePage.Channels(notResponding: .KICK))
    }

    @Test func aMessageIsAboveEveryColumnAndNeverTakesTheFocus() async {
        let model = TVModel(feed)
        let following = await model.opened()
        defer { following.cancel() }
        let asked = model.wish
        feed.push(withKickDown(sampleStreams(40)))
        await settle(until: { model.browse.failed != nil })
        #expect(model.wish == asked)
        for column in 0..<3 {
            model.focusMoved(to: .card(ids[column]))
            #expect(
                [.menuButton, .liveChannels, .filter, .tryAgain].filter(model.canFocus) == [TVSpot.tryAgain])
        }
        model.focusMoved(to: .tryAgain)
        #expect(model.canFocus(.liveChannels))
        model.focusMoved(to: .card(ids[3]))
        #expect(!model.canFocus(.tryAgain))
    }

    @Test func tryAgainAsksTheOneServiceAndTheFocusStays() async {
        let model = TVModel(feed)
        let following = await model.opened()
        defer { following.cancel() }
        feed.push(withKickDown(sampleStreams(40)))
        await settle(until: { model.browse.failed != nil })
        model.focusMoved(to: .tryAgain)
        let asked = model.wish
        model.browse.tryAgain()
        #expect(feed.asked == ["retry KICK"])
        feed.push(withKickDown(sampleStreams(39)))
        await settle(until: { model.browse.live.snapshot.rows.count == 39 })
        #expect(model.wish == asked)
    }

    @Test func whenTheMessageGoesTheFocusIsOnTheFirstCard() async {
        let model = TVModel(feed)
        let following = await model.opened()
        defer { following.cancel() }
        feed.push(withKickDown(sampleStreams(40)))
        await settle(until: { model.browse.failed != nil })
        model.focusMoved(to: .card(ids[1]))
        model.focusMoved(to: .tryAgain)
        feed.push(liveState(sampleStreams(40)))
        await settle(until: { model.wish.spot == .card(ids[0]) })
        #expect(model.wish.spot == .card(ids[0]))
    }
}
