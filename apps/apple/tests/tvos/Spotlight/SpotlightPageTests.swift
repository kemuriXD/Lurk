import LurkShared
import Testing

@testable import LurkApple

/// What Spotlight decides about the focus and asks of the core. The core has tests of its own for the pause before a
/// channel becomes the big one.
@MainActor
struct SpotlightPageTests {
    private let live = sampleStreams(20)
    private let chatting = (0..<20).map { sampleStream("Chat\($0)", category: "Just Chatting") }
    private let feed: FakeSpotlight
    private let model: TVModel

    init() {
        feed = FakeSpotlight(spotlightState([spotlightRow(nil, live), spotlightRow("Just Chatting", chatting)]))
        model = TVModel(FakeFeed(liveState(sampleStreams(8))), spotlight: feed)
        model.openingEnded()
    }

    private var page: SpotlightPage { model.spotlight }

    private func inLive(_ index: Int) -> TVSpot { spot("live", live[index]) }
    private func inChatting(_ index: Int) -> TVSpot { spot("category:just chatting", chatting[index]) }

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

    @Test func opensOnWatchAndOnePressPlaysTheChannelShown() async throws {
        let following = await opened()
        defer { following.cancel() }
        #expect(model.focused == .watch)
        var played: [String] = []
        model.onWatch = { played.append($0.displayName) }
        model.open(try #require(page.snapshot.picked))
        #expect(played == ["Channel0"])
        model.focusMoved(to: nil)
        model.streamClosed()
        #expect(model.wish.spot == .watch)
    }

    /// The focus is still in the menu when the channels arrive, on its way to what stood there before.
    @Test func channelsThatArriveWhileThePageOpensGetTheFocus() async {
        model.focusMoved(to: .menu(.spotlight))
        model.open(.spotlight)
        #expect(model.wish.spot == .loading)
        let following = Task { await page.follow() }
        defer { following.cancel() }
        await settle(until: { model.wish.spot == .watch })
        #expect(model.wish.spot == .watch)
        #expect(model.isWishOpen)
    }

    @Test func channelsThatArriveWhileTheMenuIsOpenLeaveTheFocusThere() async {
        let following = await opened()
        defer { following.cancel() }
        model.focusMoved(to: .menu(.spotlight))
        let asked = model.wish
        feed.push(spotlightState([], page: Browse.LivePage.Offline.shared))
        await settle(until: { page.snapshot.page == .offline })
        #expect(model.wish == asked)
    }

    @Test func afterAStreamTheFocusIsOnTheCardThatOpenedIt() async throws {
        let following = await opened()
        defer { following.cancel() }
        model.onWatch = { _ in }
        model.focusMoved(to: inLive(2))
        model.open(StreamRowModel(live[2]))
        #expect(model.followed == nil)
        model.focusMoved(to: nil)
        model.streamClosed()
        #expect(model.followed == .spotlight)
        #expect(model.wish.spot == inLive(2))
    }

    @Test func theCoreIsToldWhereTheFocusIsAndPicksNothingForWatch() async {
        let following = await opened()
        defer { following.cancel() }
        model.focusMoved(to: inLive(1))
        model.focusMoved(to: inChatting(0))
        model.focusMoved(to: .menu(.spotlight))
        model.focusMoved(to: .watch)
        #expect(feed.asked == ["live TWITCH:channel1", "category:just chatting TWITCH:chat0", "live -"])
    }

    @Test func aRefreshOfTheNumbersMovesNothing() async {
        let following = await opened()
        defer { following.cancel() }
        model.focusMoved(to: inLive(5))
        let asked = model.wish
        let shelves = page.shelves
        let later = (0..<20).map { sampleStream("Channel\($0)", kick: $0 % 3 == 0, viewers: 7) }
        feed.forget()
        feed.push(spotlightState([spotlightRow(nil, later), spotlightRow("Just Chatting", chatting)]))
        await settle(until: { page.snapshot.picked?.viewers == "7" })
        #expect(page.snapshot.rows.first?.channels.allSatisfy { $0.viewers == "7" } == true)
        #expect(model.wish == asked)
        #expect(page.shelves == shelves)
        #expect(feed.asked.isEmpty)
    }

    /// Every press on the remote brings a new state with the same channels in it.
    @Test func whatHasNotChangedIsNotCopiedAgain() {
        let rows = [spotlightRow(nil, live)]
        let first = SpotlightSnapshot(spotlightState(rows))
        var copied: [String] = []
        let next = SpotlightSnapshot(spotlightState(rows, picked: live[3]), after: first) { stream in
            copied.append(stream.displayName)
            return StreamRowModel(stream)
        }
        #expect(copied.isEmpty)
        #expect(next.picked?.name == "Channel3")
        #expect(next.rows.first?.channels.count == 20)
    }

    @Test func aRowIsEnteredWhereItWasLeft() async {
        let following = await opened()
        defer { following.cancel() }
        #expect(model.canFocus(inLive(0)))
        #expect(!model.canFocus(inLive(1)))
        model.focusMoved(to: inLive(0))
        #expect(model.canFocus(inLive(1)))
        model.focusMoved(to: inLive(1))
        #expect(model.canFocus(.watch))
        #expect(!model.canFocus(inChatting(1)))
        model.focusMoved(to: inChatting(0))
        #expect(!model.canFocus(.watch))
        #expect(model.canFocus(inLive(1)))
        #expect(!model.canFocus(inLive(0)))
    }

    @Test func backGoesToTheFirstRowThenToTheMenuThenOut() async {
        let following = await opened()
        defer { following.cancel() }
        model.focusMoved(to: inLive(1))
        model.focusMoved(to: inChatting(0))
        model.back?()
        #expect(model.wish.spot == inLive(1))
        model.focusMoved(to: model.wish.spot)
        model.back?()
        #expect(model.wish.spot == .menu(.spotlight))
        model.focusMoved(to: model.wish.spot)
        #expect(model.back == nil)
    }

    /// While a row still slides, the card to the left may not be on the screen yet. The menu is, and would be next.
    @Test func theMenuIsLeftOfTheFirstCardOnly() async {
        let following = await opened()
        defer { following.cancel() }
        #expect(model.canFocus(.menu(.spotlight)))
        model.focusMoved(to: inLive(0))
        #expect(model.canFocus(.menu(.spotlight)))
        model.focusMoved(to: inLive(1))
        #expect(!model.canFocus(.menu(.spotlight)))
        model.back?()
        #expect(model.wish.spot == .menu(.spotlight))
        #expect(model.canFocus(.menu(.spotlight)))
    }

    @Test func watchBelongsToTheFirstRow() async {
        let following = await opened()
        defer { following.cancel() }
        model.back?()
        #expect(model.wish.spot == .menu(.spotlight))
        model.focusMoved(to: model.wish.spot)
        model.leaveMenu()
        #expect(model.wish.spot == .watch)
    }

    @Test func aRowOnItsWayCanHaveTheFocusAndHandsItToItsFirstChannel() async {
        let following = await opened()
        defer { following.cancel() }
        feed.push(spotlightState([spotlightRow(nil, live), spotlightRow("Just Chatting", [])]))
        await settle(until: { page.snapshot.rows.last?.channels.isEmpty == true })
        let waiting = TVSpot.inRow("category:just chatting", nil)
        #expect(model.canFocus(waiting))
        model.focusMoved(to: inLive(0))
        feed.forget()
        model.focusMoved(to: waiting)
        #expect(feed.asked == ["category:just chatting -"])
        feed.push(spotlightState([spotlightRow(nil, live), spotlightRow("Just Chatting", chatting)]))
        await settle(until: { model.wish.spot == inChatting(0) })
        #expect(model.wish.spot == inChatting(0))
    }

    @Test func whenTheNetworkIsBackTheFocusGoesFromTheMessageToWatch() async throws {
        feed.push(spotlightState([], page: Browse.LivePage.Offline.shared))
        let following = await opened()
        defer { following.cancel() }
        #expect(model.focused == .answer)
        page.answer()
        #expect(feed.asked == ["refresh"])
        feed.push(spotlightState([spotlightRow(nil, live)]))
        await settle(until: { model.wish.spot == .watch })
        #expect(model.wish.spot == .watch)
    }

    @Test func eachPageKeepsItsOwnPlace() async {
        let following = await opened()
        defer { following.cancel() }
        #expect(model.followed == .spotlight)
        model.focusMoved(to: inLive(3))
        model.open(.following)
        #expect(model.followed == .following)
        #expect(model.wish.spot == .browse)
        // Nothing that comes in for a page that isn't on screen moves the focus.
        let asked = model.wish
        feed.push(spotlightState([], page: Browse.LivePage.Offline.shared))
        await settle(until: { page.snapshot.page == .offline })
        #expect(model.wish == asked)
        feed.push(spotlightState([spotlightRow(nil, live)]))
        await settle(until: { page.snapshot.page != .offline })
        model.open(.browse)
        #expect(model.followed == .browse)
        model.open(.spotlight)
        #expect(model.wish.spot == inLive(0))
    }

    @Test func afterHalfAnHourItOpensOnWatchAndTheFirstChannelAgain() async {
        var now = ContinuousClock.now
        let model = TVModel(FakeFeed(liveState(sampleStreams(8))), spotlight: feed, now: { now })
        model.open(.spotlight)
        let following = Task { await model.spotlight.follow() }
        defer { following.cancel() }
        await settle(until: { model.spotlight.snapshot.page != .loading })
        model.focusMoved(to: model.wish.spot)
        model.focusMoved(to: inLive(5))
        model.focusMoved(to: inChatting(0))
        feed.forget()
        model.wentAway()
        now += .seconds(31 * 60)
        model.cameBack()
        #expect(model.place == .browse)
        #expect(feed.asked == ["live KICK:channel0"])
        model.open(.spotlight)
        #expect(model.wish.spot == .watch)
        #expect(model.spotlight.shelves.row == 0)
    }
}
