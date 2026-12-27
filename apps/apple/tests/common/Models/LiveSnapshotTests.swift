import LurkShared
import Testing

@testable import LurkApple

struct LiveSnapshotTests {
    typealias Page = Lurk.feature.browse.LivePage

    @Test func copiesTheChannelsAndTheFilter() {
        let state = liveState(sampleStreams(3), filter: .KICK, canLoadMore: true, refreshing: true)
        let copy = LiveSnapshot(state)
        #expect(copy.rows.map(\.name) == ["Channel0", "Channel1", "Channel2"])
        #expect(copy.filter == .kick)
        #expect(copy.canLoadMore)
        #expect(!copy.loadingMore)
        #expect(copy.refreshing)
        #expect(copy.page == .channels(notResponding: nil))
    }

    @Test func namesTheServicesWhoseNextPageFailed() {
        let slice = Lurk.feature.common.PlatformSlice.Loading.shared
        let timeout = Lurk.core.common.LurkError.Timeout.shared
        let platforms = [
            Browse.TopLivePlatform(platform: .TWITCH, slice: slice, loadMoreError: nil, retrying: false),
            Browse.TopLivePlatform(platform: .KICK, slice: slice, loadMoreError: timeout, retrying: false),
        ]
        #expect(LiveSnapshot.failedMore(platforms) == [.kick])
    }

    @Test func onlyAPageWithSomethingToChooseCanBeFiltered() {
        #expect(!LiveListPage.offline.canBeFiltered)
        #expect(!LiveListPage.notResponding(nil).canBeFiltered)
        #expect(LiveListPage.notResponding(.kick).canBeFiltered)
        #expect(LiveListPage.channels(notResponding: nil).canBeFiltered)
        #expect(LiveListPage.quiet(on: .kick, instead: .twitch).canBeFiltered)
        #expect(LiveListPage.loading.canBeFiltered)
    }

    @Test func copiesEveryKindOfPage() {
        let pages: [(Page, LiveListPage)] = [
            (Page.Loading.shared, .loading),
            (Page.Offline.shared, .offline),
            (Page.Channels(notResponding: .KICK), .channels(notResponding: .kick)),
            (Page.Quiet(on: .KICK, instead: .TWITCH), .quiet(on: .kick, instead: .twitch)),
            (Page.Quiet(on: nil, instead: nil), .quiet(on: nil, instead: nil)),
            (Page.NotResponding(platform: .TWITCH), .notResponding(.twitch)),
            (Page.NotResponding(platform: nil), .notResponding(nil)),
        ]
        for (page, wanted) in pages {
            #expect(LiveSnapshot(liveState(page: page)).page == wanted)
        }
    }
}
