import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// How the app and the system's menu hand the focus to each other.
@MainActor
struct TVMenuTests {
    private let feed: FakeFeed
    private let ids: [String]

    init() {
        let streams = sampleStreams(40)
        feed = FakeFeed(liveState(streams, canLoadMore: true))
        ids = streams.map { StreamRowModel($0).id }
    }

    /// The system's menu says nothing. All that can be seen is that nothing on the page has the focus.
    @Test func fromTheMenuTheFocusGoesBackToTheSameCard() async {
        let model = TVModel(feed, hasMenu: true)
        let following = await model.opened()
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[4]))
        model.focusMoved(to: nil)
        // It may also be on its way from one card to the next.
        #expect(!model.isMenuOpen)
        #expect(model.canFocus(.card(ids[7])))
        await settle(until: { model.isMenuOpen })
        #expect(ids.filter { model.canFocus(.card($0)) } == [ids[4]])
        #expect(!model.canFocus(.filter))
        #expect(!model.isWishOpen)
    }

    /// The next press may come right away.
    @Test func theMenuCountsAsOpenAsSoonAsItHasTheFocus() async {
        let model = TVModel(feed, hasMenu: true)
        let following = await model.opened()
        defer { following.cancel() }
        model.focusFound()
        model.focusMoved(to: .card(ids[4]))
        await settle(for: 0.1)
        #expect(!model.isMenuOpen)
        model.focusFound()
        model.focusMoved(to: nil)
        await settle(until: { model.isMenuOpen }, for: 0.2)
        #expect(model.isMenuOpen)
    }

    @Test func aListThatComesInWhileTheMenuIsOpenLeavesTheFocusThere() async {
        let model = TVModel(feed, hasMenu: true)
        let following = await model.opened()
        defer { following.cancel() }
        model.focusMoved(to: nil)
        await settle(until: { model.isMenuOpen })
        let asked = model.wish
        feed.push(liveState(page: Browse.LivePage.Offline.shared))
        await settle(until: { model.browse.live.snapshot.page == .offline })
        #expect(model.wish == asked)
        #expect(model.canFocus(.answer))
    }

    @Test(arguments: [TVSpot.menuButton, nil])
    func theSystemsMenuComesWithTheFirstPressThatLeadsThere(button: TVSpot?) async throws {
        let model = TVModel(feed, hasMenu: false)
        let following = await model.opened()
        defer { following.cancel() }
        #expect(!model.hasMenu)
        if let button {
            model.focusMoved(to: button)
        } else {
            let back = try #require(model.back)
            back()
        }
        #expect(model.hasMenu && model.isMenuOpen)
        // The system finds nothing else to give the focus to.
        #expect(!ids.contains { model.canFocus(.card($0)) })
        #expect(model.back == nil)
        model.focusFound()
        await settle(until: { model.canFocus(.card(ids[0])) })
        #expect(ids.filter { model.canFocus(.card($0)) } == [ids[0]])
    }

    @Test func leftOpensTheMenuFromTheFirstColumnOnly() async {
        let model = TVModel(feed, hasMenu: false)
        let following = await model.opened()
        defer { following.cancel() }
        model.focusMoved(to: .card(ids[7]))
        await settle(for: 0.1)
        model.pressed(.left)
        await settle(for: 0.1)
        #expect(!model.hasMenu)
        // Told only after the focus has moved, on a slow device much later: that press has done its work.
        model.focusFound(byPress: true)
        model.focusMoved(to: .card(ids[6]))
        await settle(for: 0.25)
        model.pressed(.left)
        await settle(for: 0.1)
        #expect(!model.hasMenu)
        model.pressed(.left)
        await settle(until: { model.hasMenu })
        #expect(model.hasMenu)
    }

    @Test func thePressRightAfterTheFocusCameByItselfCounts() async {
        let model = TVModel(feed, hasMenu: false)
        let following = await model.opened()
        defer { following.cancel() }
        model.pressed(.left)
        await settle(until: { model.hasMenu })
        #expect(model.menu == 1)
    }

    /// The system shows the card with the focus a little before the page is told.
    @Test func aPressBeforeThePageKnowsOfItsFocusCountsOnceItDoes() async {
        let model = TVModel(feed, hasMenu: false)
        model.openingEnded()
        let following = Task { await model.browse.live.follow() }
        defer { following.cancel() }
        await settle(until: { model.wish.number > 0 })
        model.pressed(.left)
        await settle(for: 0.2)
        #expect(!model.hasMenu)
        model.focusMoved(to: model.wish.spot)
        await settle(until: { model.hasMenu })
        #expect(model.menu == 1)
    }

    /// While the choices of the filter close, nothing on the page hears Back.
    @Test(arguments: [false, true])
    func backWhileTheFilterClosesOpensTheMenuOnce(hasMenu: Bool) async {
        let model = TVModel(feed, hasMenu: hasMenu)
        let following = await model.opened()
        defer { following.cancel() }
        let before = model.menu
        model.focusMoved(to: .filter)
        model.focusMoved(to: nil)
        for _ in 0..<2 {
            model.backWentDown()
            model.backWasLost()
        }
        await settle(for: 0.2)
        #expect(model.menu == before)
        model.focusMoved(to: .filter)
        await settle(for: 0.6)
        #expect(model.menu == before + 1)
    }

    /// Its button is on the screen as long as the page is at its top.
    @Test func furtherDownTheAppOpensTheMenuItself() async throws {
        let model = TVModel(feed, hasMenu: true)
        let following = await model.opened()
        defer { following.cancel() }
        #expect(model.back == nil)
        model.focusMoved(to: .card(ids[22]))
        let before = model.menu
        let back = try #require(model.back)
        back()
        #expect(model.menu == before + 1 && model.isMenuOpen)
        // A slow device needs a while for its menu.
        await settle(for: 0.8)
        #expect(!model.canFocus(.card(ids[22])))
        model.focusFound()
        #expect(model.canFocus(.card(ids[22])))
        #expect(model.back == nil)
    }

    @Test func aPressThatTheSystemIgnoredOpensTheMenuAllTheSame() async {
        let model = TVModel(feed, hasMenu: true)
        let following = await model.opened()
        defer { following.cancel() }
        let before = model.menu
        // This one the system has heard.
        model.backWentDown()
        model.focusMoved(to: nil)
        await settle(for: 0.5)
        #expect(model.menu == before)
        model.focusMoved(to: .card(ids[0]))
        model.backWentDown()
        await settle(until: { model.menu > before })
        #expect(model.menu == before + 1)
        model.focusMoved(to: .card(ids[0]))
        model.onWatch = { _ in }
        model.open(StreamRowModel(sampleStream()))
        model.backWentDown()
        await settle(for: 0.5)
        #expect(model.menu == before + 1)
    }
}
