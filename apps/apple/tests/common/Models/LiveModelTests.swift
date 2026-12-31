import LurkShared
import Testing

@testable import LurkApple

@MainActor
struct LiveModelTests {
    private let feed = FakeFeed(liveState(sampleStreams(3), canLoadMore: true))

    /// A model that has taken in what the feed holds.
    private func followed(_ model: LiveModel) async -> Task<Void, Never> {
        let following = Task { await model.follow() }
        await settle(until: { model.snapshot.rows.count == feed.current.streams.count })
        return following
    }

    @Test func copiesEachStateOnce() async {
        var copies = 0
        let model = LiveModel(feed: feed) { state in
            copies += 1
            return LiveSnapshot(state)
        }
        let following = await followed(model)
        defer { following.cancel() }
        #expect(copies == 1)
        feed.push(liveState(sampleStreams(5)))
        await settle(until: { model.snapshot.rows.count == 5 })
        #expect(model.snapshot.rows.count == 5)
        #expect(copies == 2)
    }

    @Test func whoeverIsToldOfANewListReadsTheNewOne() async {
        let model = LiveModel(feed: feed)
        let following = await followed(model)
        defer { following.cancel() }
        let read = ReadWhenTold { model.snapshot.filter }
        feed.push(liveState(sampleStreams(5), filter: .KICK))
        await settle(until: { read.value != nil })
        #expect(read.value == .kick)
    }

    @Test func aTapOpensTheStreamOnceAndTwiceQuicklyStillOnce() async throws {
        var now = ContinuousClock.now
        let model = LiveModel(feed: feed, now: { now })
        let following = await followed(model)
        defer { following.cancel() }
        var opened: [String] = []
        model.onWatch = { opened.append($0.displayName) }
        let row = try #require(model.snapshot.rows.last)

        model.open(row)
        now += .milliseconds(150)
        model.open(row)
        #expect(opened == ["Channel2"])

        now += .seconds(1)
        model.open(row)
        #expect(opened == ["Channel2", "Channel2"])
    }

    @Test func nearTheEndItAsksForMoreOnlyWhenThereIsMore() async {
        let model = LiveModel(feed: feed)
        let following = await followed(model)
        defer { following.cancel() }
        model.nearEnd()
        #expect(feed.asked == ["more"])

        feed.push(liveState(sampleStreams(4), canLoadMore: true, loadingMore: true))
        await settle(until: { model.snapshot.loadingMore })
        model.nearEnd()
        feed.push(liveState(sampleStreams(5), canLoadMore: false))
        await settle(until: { model.snapshot.rows.count == 5 })
        model.nearEnd()
        #expect(feed.asked == ["more"])
    }

    @Test func choosingAServiceClosesTheSheetAndAsksForIt() {
        let model = LiveModel(feed: feed)
        model.isChoosingFilter = true
        model.choose(.kick)
        #expect(!model.isChoosingFilter)
        #expect(feed.asked == ["filter KICK"])
        #expect(model.returnsToTop == 1)
    }

    /// Refreshes in a task of its own, and says when that has returned.
    private func refreshing(_ model: LiveModel) -> (task: Task<Void, Never>, isOver: () -> Bool) {
        var isOver = false
        let task = Task {
            await model.refresh()
            isOver = true
        }
        return (task, { isOver })
    }

    @Test func aRefreshLastsUntilTheAnswerIsIn() async {
        let model = LiveModel(feed: feed, patience: .seconds(60))
        let following = await followed(model)
        defer { following.cancel() }
        let refresh = refreshing(model)
        await settle(until: { !feed.asked.isEmpty })
        #expect(feed.asked == ["refresh"])

        feed.push(liveState(sampleStreams(3), refreshing: true))
        await settle(for: 0.2)
        #expect(!refresh.isOver())
        feed.push(liveState(sampleStreams(4)))
        await settle(until: refresh.isOver)
        #expect(refresh.isOver())
    }

    /// The system's control ends with a jump when a finger still holds the list.
    @Test func aRefreshDoesNotEndWhileTheListIsHeld() async {
        let model = LiveModel(feed: feed, patience: .milliseconds(50))
        model.isHeld = true
        let refresh = refreshing(model)
        await settle(for: 0.3)
        #expect(!refresh.isOver())
        model.isHeld = false
        await settle(until: refresh.isOver)
        #expect(refresh.isOver())
    }

    @Test func aRefreshThatChangesNothingStillEnds() async {
        let model = LiveModel(feed: feed, patience: .milliseconds(50))
        let refresh = refreshing(model)
        await settle(until: refresh.isOver)
        #expect(refresh.isOver())
    }

    @Test func aCancelledRefreshEnds() async {
        let model = LiveModel(feed: feed, patience: .seconds(60))
        let refresh = refreshing(model)
        await settle(until: { !feed.asked.isEmpty })
        feed.push(liveState(sampleStreams(3), refreshing: true))
        refresh.task.cancel()
        await settle(until: refresh.isOver)
        #expect(refresh.isOver())
    }

    @Test func aSecondRefreshAsksAndWaitsAsTheFirstDid() async {
        let model = LiveModel(feed: feed, patience: .seconds(60))
        for turn in 1...2 {
            let refresh = refreshing(model)
            await settle(until: { feed.asked.count == turn })
            feed.push(liveState(sampleStreams(3), refreshing: true))
            await settle(for: 0.2)
            #expect(!refresh.isOver())
            feed.push(liveState(sampleStreams(3)))
            await settle(until: refresh.isOver)
            #expect(refresh.isOver())
        }
        #expect(feed.asked == ["refresh", "refresh"])
    }

    @Test func retryAsksTheServiceThatFailed() async {
        let model = LiveModel(feed: feed)
        let following = await followed(model)
        defer { following.cancel() }
        feed.push(liveState(sampleStreams(2), page: Browse.LivePage.Channels(notResponding: .KICK)))
        await settle(until: { model.snapshot.rows.count == 2 })
        model.retry()
        feed.push(liveState(page: Browse.LivePage.NotResponding(platform: nil)))
        await settle(until: { model.snapshot.rows.isEmpty })
        model.retry()
        #expect(feed.asked == ["retry KICK", "refresh"])
    }

    @Test func aFailedNextPageIsAskedForFromItsOwnService() {
        let model = LiveModel(feed: feed)
        model.retry(.kick)
        model.retry(.twitch)
        #expect(feed.asked == ["retry KICK", "retry TWITCH"])
    }
}
