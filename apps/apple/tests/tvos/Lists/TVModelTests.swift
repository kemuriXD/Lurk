import LurkShared
import Testing

@testable import LurkApple

/// What the TV app decides about the focus, Back and the time away. That the system does as it is told is for the
/// tests that press the remote.
@MainActor
struct TVModelTests {
    private let feed: FakeFeed
    private let ids: [String]

    init() {
        let streams = sampleStreams(40)
        feed = FakeFeed(liveState(streams, canLoadMore: true))
        ids = streams.map { StreamRowModel($0).id }
    }

    /// A model that follows its list, with the focus where it asked for it.
    private func opened(_ model: TVModel) async -> Task<Void, Never> {
        model.openingEnded()
        let following = Task { await model.browse.live.follow() }
        await settle(until: { model.wish.number > 0 })
        model.focusMoved(to: model.wish.spot)
        return following
    }

    @Test func theFirstChannelGetsTheFocus() async {
        let model = TVModel(feed)
        let following = await opened(model)
        defer { following.cancel() }
        #expect(model.focused == .card(ids[0]))
    }

    @Test func aRefreshAsksForNoOtherFocus() async {
        let model = TVModel(feed)
        let following = await opened(model)
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[9]))
        let asked = model.wish
        feed.push(liveState((0..<40).map { sampleStream("Channel\($0)", kick: $0 % 3 == 0, viewers: 7) }))
        await settle(until: { model.browse.live.snapshot.rows.first?.viewers == "7" })
        #expect(model.browse.live.snapshot.rows.first?.viewers == "7")
        #expect(model.wish == asked)
        #expect(model.browse.grid.focusedID == ids[9])
    }

    @Test func nearTheEndItAsksForMoreAndAFailedPageAgain() async {
        var failed: [Service] = []
        let live = LiveModel(feed: feed) { state in
            var copy = LiveSnapshot(state)
            copy.failedMore = failed
            return copy
        }
        let model = TVModel(live: live, spotlight: FakeSpotlight(spotlightState([])))
        let following = await opened(model)
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[27]))
        #expect(feed.asked.isEmpty)
        model.focusMoved(to: .card(ids[28]))
        #expect(feed.asked == ["more"])
        failed = [.kick]
        feed.push(feed.current)
        await settle(until: { !model.browse.live.snapshot.failedMore.isEmpty })
        model.focusMoved(to: .card(ids[29]))
        #expect(feed.asked == ["more", "retry KICK"])
    }

    @Test func theHeaderIsReachedFromTheFirstRowOnly() async {
        let model = TVModel(feed)
        let following = await opened(model)
        defer { following.cancel() }
        #expect(model.canFocus(.filter(.kick)))
        model.focusMoved(to: .card(ids[4]))
        #expect(!model.canFocus(.filter(.kick)))
        #expect(model.canFocus(.card(ids[8])))
    }

    @Test func theMenuIsEnteredAtTheCurrentPlaceAndLeftToTheSameCard() async {
        let model = TVModel(feed)
        let following = await opened(model)
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[4]))
        #expect(TVPlace.allCases.filter { model.canFocus(.menu($0)) } == [.browse])
        model.focusMoved(to: .menu(.browse))
        #expect(model.isMenuOpen)
        #expect(TVPlace.allCases.filter { model.canFocus(.menu($0)) } == [.spotlight, .following, .browse])
        #expect(ids.filter { model.canFocus(.card($0)) } == [ids[4]])
    }

    @Test func whileAStreamIsOpenNothingUnderItCanHaveTheFocusAndTheListRests() async throws {
        let model = TVModel(feed)
        let following = await opened(model)
        defer { following.cancel() }
        let row = try #require(model.browse.live.snapshot.rows.dropFirst(5).first)
        model.focusMoved(to: .card(row.id))
        model.open(row)
        // Nothing opens streams yet.
        #expect(!model.isWatching)

        var opened: [String] = []
        model.onWatch = { opened.append($0.displayName) }
        model.open(row)
        #expect(opened == [row.name])
        #expect(model.followed == nil)
        #expect(!model.canFocus(.card(row.id)))
        #expect(!model.canFocus(.menu(.browse)))

        model.focusMoved(to: nil)
        model.streamClosed()
        #expect(model.followed == .browse)
        #expect(model.wish.spot == .card(row.id))
    }

    @Test func aPressDuringTheOpeningOpensNothing() async throws {
        let model = TVModel(feed)
        let following = Task { await model.browse.live.follow() }
        defer { following.cancel() }
        await settle(until: { model.wish.number > 0 })
        model.onWatch = { _ in }
        model.open(try #require(model.browse.live.snapshot.rows.first))
        #expect(!model.isWatching)
    }

    /// The system looks for something else to focus when a card goes away, and may be quicker.
    @Test func aDetourOfTheFocusIsNotWhatTheViewerWanted() async {
        let model = TVModel(feed)
        let following = await opened(model)
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[22]))
        model.focusMoved(to: .menu(.browse))
        model.leaveMenu()
        #expect(model.isWishOpen)
        model.focusMoved(to: nil)
        model.focusMoved(to: .card(ids[8]))
        #expect(model.browse.grid.focusedID == ids[22])
        model.focusMoved(to: .card(ids[22]))
        #expect(!model.isWishOpen)
        model.focusMoved(to: .card(ids[23]))
        #expect(model.browse.grid.focusedID == ids[23])
    }

    @Test func backIsLeftToTheSystemOnlyInTheMenu() async {
        let model = TVModel(feed)
        let following = await opened(model)
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[22]))
        model.back?()
        #expect(model.wish.spot == .card(ids[2]))
        #expect(model.browse.grid.top == 0)
        model.focusMoved(to: model.wish.spot)
        model.back?()
        #expect(model.wish.spot == .menu(.browse))
        model.focusMoved(to: model.wish.spot)
        #expect(model.back == nil)
        // The row the page is on makes no difference in the menu.
        model.focusMoved(to: .card(ids[22]))
        model.focusMoved(to: .menu(.browse))
        #expect(model.back == nil)
    }

    @Test(arguments: [(29, TVPlace.following), (30, .browse)])
    func afterHalfAnHourItStartsAfresh(minutes: Int, place: TVPlace) async {
        var now = ContinuousClock.now
        let model = TVModel(feed, now: { now })
        let following = await opened(model)
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[22]))
        model.open(.following)
        model.wentAway()
        #expect(model.followed == nil)
        now += .seconds(minutes * 60)
        model.cameBack()
        #expect(model.place == place)
        #expect(model.browse.grid.top == (place == .browse ? 0 : 5))
    }

    @Test func aStreamThatStoppedIsClosedAfterHalfAnHourAndOneThatPlaysIsNot() async {
        for isPlaying in [false, true] {
            var now = ContinuousClock.now
            let model = TVModel(feed, now: { now })
            let following = await opened(model)
            defer { following.cancel() }
            model.onWatch = { _ in }
            model.onLeaveStream = { [weak model] in model?.streamClosed() }
            model.isPlaying = { isPlaying }
            model.open(StreamRowModel(sampleStream()))
            model.wentAway()
            now += .seconds(3600)
            model.cameBack()
            #expect(model.isWatching == isPlaying)
        }
    }

    /// The core shows the other channels at once, without an empty list in between.
    @Test func theChannelsOfAnotherFilterStartAtTheirFirst() async {
        let kick = (0..<8).map { sampleStream("Kick\($0)", kick: true, viewers: Int64(500 - $0)) }
        let kickOnly = FakeFeed(liveState(kick, filter: .KICK))
        let model = TVModel(kickOnly)
        let following = await opened(model)
        defer { following.cancel() }
        model.focusMoved(to: .filter(.all))
        model.browse.choose(.all)
        kickOnly.push(liveState(sampleStreams(12) + kick))
        await settle(until: { model.browse.live.snapshot.rows.count == 20 })
        #expect(model.browse.grid.index == 0)
        #expect(model.browse.grid.top == 0)
        #expect(model.onPage == .filter(.all))
        #expect(model.canFocus(.card(ids[0])))
    }

    @Test func startedAfreshItIsOnWhicheverChannelIsFirstThen() async {
        var now = ContinuousClock.now
        let model = TVModel(feed, now: { now })
        let following = await opened(model)
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[22]))
        model.wentAway()
        now += .seconds(31 * 60)
        model.cameBack()
        model.focusMoved(to: model.wish.spot)
        #expect(model.focused == .card(ids[0]))
        feed.push(liveState(sampleStreams(40).reversed()))
        await settle(until: { model.wish.spot == .card(ids[39]) })
        #expect(model.wish.spot == .card(ids[39]))
        #expect(model.browse.grid.top == 0)
        // From the first press on, the focus stays on its card again.
        model.focusMoved(to: model.wish.spot)
        model.focusMoved(to: .card(ids[38]))
        feed.push(liveState(sampleStreams(40)))
        await settle(until: { model.browse.grid.index == 38 })
        #expect(model.browse.grid.focusedID == ids[38])
    }

    /// A press is as good as a move: after the stream the focus is on what was watched, wherever that is now.
    @Test func afterAStreamFromTheFirstCardTheFocusFollowsIt() async throws {
        let model = TVModel(feed)
        let following = await opened(model)
        defer { following.cancel() }
        model.onWatch = { _ in }
        model.open(try #require(model.browse.live.snapshot.rows.first))
        feed.push(liveState(sampleStreams(40).reversed()))
        await settle(until: { model.browse.live.snapshot.rows.first?.id == ids[39] })
        model.focusMoved(to: nil)
        model.streamClosed()
        #expect(model.wish.spot == .card(ids[0]))
        #expect(model.browse.grid.index == 39)
    }

    @Test func anotherFilterStartsAtTheTopAndKeepsTheFocus() async {
        let model = TVModel(feed)
        let following = await opened(model)
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[3]))
        model.focusMoved(to: .filter(.kick))
        let asked = model.wish
        model.browse.choose(.kick)
        #expect(feed.asked == ["filter KICK"])
        feed.push(liveState(page: Browse.LivePage.Loading.shared))
        await settle(until: { model.browse.live.snapshot.page == .loading })
        #expect(model.wish == asked)
        #expect(model.browse.grid.index == 0)
    }
}
