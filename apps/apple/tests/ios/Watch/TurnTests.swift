import Testing
import UIKit

@testable import LurkApple

/// Only the video turns, and it plays on while it does.
@MainActor
struct TurnTests {
    private let turning = Turning()

    @Test func aStreamTurnsWithThePhone() {
        #expect(turning.orientations == .allButUpsideDown)
    }

    @Test func theButtonTurnsItUntilThePhoneIsHeldThatWay() {
        turning.turn(to: .sideways)
        #expect(turning.orientations == .landscape)
        turning.isHeld(.upright)
        turning.isHeld(nil)
        #expect(turning.orientations == .landscape)
        turning.isHeld(.sideways)
        #expect(turning.orientations == .allButUpsideDown)
        turning.turn(to: .upright)
        #expect(turning.orientations == .portrait)
        turning.isHeld(.upright)
        #expect(turning.orientations == .allButUpsideDown)
    }

    @Test func theNextStreamStartsWithoutTheWishOfTheLast() {
        let phone = PhoneModel(live: LiveModel(feed: FakeFeed()))
        #expect(phone.orientations == .portrait)
        phone.live.onWatch(sampleStream())
        #expect(phone.orientations == .allButUpsideDown)
        phone.turning.turn(to: .sideways)
        #expect(phone.orientations == .landscape)
        phone.watch.close()
        #expect(phone.orientations == .portrait)
        phone.live.onWatch(sampleStream())
        #expect(phone.orientations == .allButUpsideDown)
    }

    @Test func thePhoneLyingFlatIsHeldNoWay() {
        #expect(Way(.portrait) == .upright)
        #expect(Way(.landscapeLeft) == .sideways)
        #expect(Way(.landscapeRight) == .sideways)
        #expect(Way(.faceUp) == nil)
        #expect(Way(.portraitUpsideDown) == nil)
    }

    @Test func theAppAsksTheSystemForTheWayAStreamMayTurn() async throws {
        let page = try await WatchPage()
        defer { page.close() }
        var asked: [UIInterfaceOrientationMask] = []
        page.phone.onTurn = { asked.append($0) }
        await page.show(watchState(sampleStream()))
        try page.screen.press("Full screen")
        await settle(until: { !asked.isEmpty })
        page.phone.watch.close()
        await settle(until: { asked.count > 1 })
        page.phone.live.onWatch(sampleStream())
        await settle(until: { asked.count > 2 })
        #expect(asked == [.landscape, .portrait, .allButUpsideDown])
    }

    /// Hidden behind the stream, the list isn't laid out for a screen that it never has.
    @Test func theListKeepsItsPlaceWhileTheStreamTurns() async throws {
        let page = try await WatchPage()
        defer { page.close() }
        page.phone.watch.close()
        await settle(until: { page.phone.live.snapshot.rows.count == 30 })
        await settle(for: 0.3)
        try await page.screen.scroll(to: 800)
        // Before 26 the title gets smaller then, and the list moves by as much.
        let place = try page.screen.list().contentOffset.y
        let width = try page.screen.list().bounds.width
        page.phone.live.onWatch(sampleStream())
        await page.turn(WatchPage.sideways)
        #expect(try page.screen.list().bounds.width == width)
        await page.turn(WatchPage.upright)
        page.phone.watch.close()
        await settle(for: 0.3)
        let offset = try page.screen.list().contentOffset.y
        #expect(offset == place)
    }
}

extension LurkPlayerTests {
    @MainActor
    final class Turns: PlayerStage {
        @Test func uprightSidewaysUprightKeepsTheSurfaceAndLoadsOnce() async throws {
            let feed = FakeWatchFeed()
            engine.channels[1] = await Broadcast()
            feed.onSend = { [player] order in
                guard order.hasPrefix("open") else { return }
                player.load(id: 1, address: Broadcast.address, play: true, behindLive: nil)
            }
            let page = try await WatchPage(feed: feed, player: player)
            defer { page.close() }
            try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
            await page.show(watchState(sampleStream()))
            let place = try #require(player.screen.superview)
            let loaded = try #require(player.current)
            let reports = engine.states(of: 1)
            #expect(player.screen.bounds.size == CGSize(width: 402, height: 226))

            await page.turn(WatchPage.sideways)
            #expect(player.screen.superview === place)
            #expect(player.screen.bounds.size == WatchPage.sideways)
            #expect(loaded.layer.isReadyForDisplay)
            await page.turn(WatchPage.upright)
            #expect(player.screen.superview === place)
            #expect(player.screen.bounds.size == CGSize(width: 402, height: 226))

            #expect(player.current === loaded)
            #expect(loaded.layer.isReadyForDisplay)
            #expect(lines.filter { $0.hasPrefix("load") } == ["load 1"])
            #expect(engine.states(of: 1) == reports)
            #expect(page.feed.asked == ["open PixelHarbor"])
            player.unload()
        }
    }
}
