import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// The list as it is shown: it follows the core only while seen, asks for more near its end, and keeps its place.
@MainActor
struct LiveScreenTests {
    private let feed = FakeFeed(liveState(sampleStreams(30), canLoadMore: true))

    private func shown(_ phone: PhoneModel) async throws -> Screen {
        phone.openingEnded()
        let screen = try Screen(PhoneRoot(model: phone).environment(\.holdsStill, true))
        await settle(until: { phone.live.snapshot.rows.count == feed.current.streams.count })
        await screen.rest()
        return screen
    }

    private func phone(_ live: LiveModel? = nil) -> PhoneModel {
        PhoneModel(live: live ?? LiveModel(feed: feed))
    }

    @Test func loadingStartsAtTheSameMomentAsTheOpening() async throws {
        let phone = phone()
        let screen = try Screen(PhoneRoot(model: phone))
        defer { screen.close() }
        await settle(until: { feed.isFollowed }, for: 0.4)
        #expect(feed.isFollowed)
        #expect(phone.isOpening)
    }

    /// The other pages stay as they were left, and VoiceOver must not wander into them.
    @Test func voiceOverReadsOnlyThePageThatIsSeen() async throws {
        let phone = phone()
        let screen = try await shown(phone)
        defer { screen.close() }
        let ofFollowing = "Your channels, in one place"
        let ofBrowse = "Live channels"
        #expect(screen.controls().contains { $0.label == ofBrowse })
        #expect(!screen.controls().contains { $0.label == ofFollowing })
        phone.tab = .following
        await settle(until: { screen.has(ofFollowing) && !screen.has(ofBrowse) }, for: 20)
        #expect(screen.controls().contains { $0.label == ofFollowing })
        #expect(!screen.controls().contains { $0.label == ofBrowse })
        #expect(screen.controls().contains { $0.label == "Browse" })
    }

    @Test func voiceOverReadsNothingBehindTheOpening() async throws {
        let phone = phone()
        let screen = try Screen(PhoneFrame(model: phone))
        defer { screen.close() }
        await settle(for: 0.3)
        #expect(screen.controls().isEmpty)
        phone.openingEnded()
        await settle(until: { screen.has("Browse") }, for: 20)
        #expect(screen.controls().contains { $0.label == "Browse" })
    }

    @Test func nearTheEndItLoadsMore() async throws {
        let screen = try await shown(phone())
        defer { screen.close() }
        #expect(feed.asked.isEmpty)
        let list = try screen.list()
        try await screen.scroll(to: list.contentSize.height - list.bounds.height)
        await settle(until: { !feed.asked.isEmpty })
        #expect(feed.asked == ["more"])
    }

    @Test func comingBackFromAnotherTabKeepsThePlace() async throws {
        let phone = phone()
        let screen = try await shown(phone)
        defer { screen.close() }
        try await screen.scroll(to: 800)
        // Before 26 the title gets smaller then, and the list moves by as much.
        let place = try screen.list().contentOffset.y
        phone.tab = .following
        await settle(until: { !feed.isFollowed })
        #expect(!feed.isFollowed)
        phone.tab = .browse
        await settle(until: { feed.isFollowed })
        await settle(for: 0.3)
        let offset = try screen.list().contentOffset.y
        #expect(offset == place)
    }

    @Test func aNewOrderDoesNotMoveWhatIsBeingRead() async throws {
        let phone = phone()
        let screen = try await shown(phone)
        defer { screen.close() }
        try await screen.scroll(to: 1100)
        // What stands under the tabs, above the button and the bar.
        let read = CGRect(x: 0, y: 130, width: 402, height: 560)
        let before = try pixels(of: screen.image(), in: read)
        let newcomers = (0..<3).map { sampleStream("Newcomer\($0)", viewers: 20000) }
        feed.push(liveState(newcomers + sampleStreams(30), canLoadMore: true))
        await settle(until: { phone.live.snapshot.rows.count == 33 })
        await settle(for: 0.6)
        #expect(try pixels(of: screen.image(), in: read) == before)
    }

    private func pixels(of image: UIImage, in area: CGRect) throws -> Data {
        let scaled = area.applying(CGAffineTransform(scaleX: image.scale, y: image.scale))
        let part = try #require(image.cgImage?.cropping(to: scaled))
        return try #require(UIImage(cgImage: part).pngData())
    }

    @Test func atTheTopANewOrderComesInAbove() async throws {
        let phone = phone()
        let screen = try await shown(phone)
        defer { screen.close() }
        feed.push(liveState([sampleStream("Newcomer", viewers: 20000)] + sampleStreams(30)))
        await settle(until: { phone.live.snapshot.rows.count == 31 })
        await settle(for: 0.5)
        #expect(try screen.list().isAtTop)
    }

    /// What went wrong comes down from under the page switch while the list makes room, and goes the same way.
    @Test func aNoticeComesInAndTheListMakesRoom() async throws {
        let phone = phone()
        phone.openingEnded()
        let room = HandMovement()
        let screen = try Screen(PhoneRoot(model: phone).environment(\.movement, room.animation))
        defer { screen.close() }
        await settle(until: { phone.live.snapshot.rows.count == 30 })
        await settle(for: 0.5)
        for failed in [Lurk.core.model.Platform.KICK, nil] {
            let first = try screen.firstPicture()
            let way: CGFloat = failed == nil ? -80 : 80
            for progress in [0.5, 1] {
                room.progress = progress
                if progress < 1 {
                    let page = Browse.LivePage.Channels(notResponding: failed)
                    feed.push(liveState(sampleStreams(30), page: page))
                }
                let place = first + way * progress
                await settle(until: { (try? abs(screen.firstPicture() - place) < 1) ?? false }, for: 20)
                #expect(try abs(screen.firstPicture() - place) < 1)
            }
        }
    }

    @Test func isBroughtToTheTopEachTimeItIsAskedTo() async throws {
        let phone = phone()
        let screen = try await shown(phone)
        defer { screen.close() }
        for _ in 0..<2 {
            try await screen.scroll(to: 900)
            phone.live.toTop()
            await settle(until: { (try? screen.list().isAtTop) == true })
            #expect(try screen.list().isAtTop)
        }
    }

    @Test func aStateIsReadOnce() async throws {
        var copies = 0
        let live = LiveModel(feed: feed) { state in
            copies += 1
            return LiveSnapshot(state)
        }
        let phone = phone(live)
        let screen = try await shown(phone)
        defer { screen.close() }
        for redraw in 0..<100 {
            live.isChoosingFilter = redraw.isMultiple(of: 2)
            screen.window.layoutIfNeeded()
            await Task.yield()
        }
        await settle(for: 0.3)
        #expect(copies == 1)
    }

    @Test func theSystemsControlStaysFromThePullUntilTheAnswerIsIn() async throws {
        let live = LiveModel(feed: feed, patience: .seconds(60))
        let screen = try await shown(phone(live))
        defer { screen.close() }
        let control = try #require(try screen.list().refreshControl)
        control.beginRefreshing()
        control.sendActions(for: .valueChanged)
        await settle(until: { !feed.asked.isEmpty })
        #expect(feed.asked == ["refresh"])

        // A new list on the way in must not end it.
        feed.push(liveState(sampleStreams(31), refreshing: true))
        await settle(until: { live.snapshot.rows.count == 31 })
        await settle(for: 0.5)
        #expect(control.isRefreshing)
        feed.push(liveState(sampleStreams(32)))
        await settle(until: { !control.isRefreshing })
        #expect(!control.isRefreshing)
    }

    @Test func theScreenLeavesTheTopAndBottomAsDrawn() {
        let notched = PhoneEdges(EdgeInsets(top: 62, leading: 0, bottom: 34, trailing: 0))
        #expect(notched.top == 62)
        #expect(FloatingBar18.gap(over: 34) == 18)
        let small = PhoneEdges(EdgeInsets(top: 20, leading: 0, bottom: 0, trailing: 0))
        #expect(small.top == 32)
        #expect(FloatingBar18.gap(over: 0) == 12)
    }
}
