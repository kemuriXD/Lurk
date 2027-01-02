import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

@MainActor
@Suite(.serialized)
struct ChatPageTests {
    private typealias Sample = SampleChat

    private func rows(_ count: Int) -> [Sample.Row] {
        (0..<count).map { Sample.row("m\($0)", Sample.everybody[$0 % 8], [Sample.text("message \($0)")]) }
    }

    @Test func theCoreIsConnectedOnlyWhileChatIsSeen() async throws {
        let page = try await ChatPhone()
        defer { page.close() }
        await settle(until: { page.chat.isFollowed })
        #expect(page.chat.isFollowed)

        await page.turn(WatchPage.sideways)
        #expect(page.chat.isFollowed)
        page.phone.chat.toggleSideways()
        await settle(until: { !page.chat.isFollowed })
        #expect(!page.chat.isFollowed)
        await page.turn(WatchPage.upright)
        await settle(until: { page.chat.isFollowed })
        #expect(page.chat.isFollowed)

        page.phone.wentAway()
        await settle(until: { !page.chat.isFollowed })
        #expect(!page.chat.isFollowed)
        page.phone.cameBack()
        await settle(until: { page.chat.isFollowed })
        #expect(page.chat.isFollowed)
        #expect(page.chat.asked.suffix(2) == ["app left", "app returned"])

        page.phone.watch.close()
        await settle(until: { !page.chat.isFollowed })
        #expect(!page.chat.isFollowed)
    }

    @Test func aPausedStreamKeepsItsChat() async throws {
        let page = try await ChatPhone()
        defer { page.close() }
        await page.show(Sample.state(rows(3)))
        page.feed.push(watchState(page.feed.current.stream, .PAUSED, live: false))
        await settle(for: 0.3)
        #expect(page.chat.isFollowed)
        #expect(page.list?.rows.count == 3)
    }

    @Test func newMessagesAreCountedAndTheButtonGoesToThem() async throws {
        let page = try await ChatPhone()
        defer { page.close() }
        await page.show(Sample.state(rows(50)))
        let list = try #require(page.list)
        list.list.contentOffset.y = 200
        list.scrolled()
        await page.show(Sample.state(rows(62)))
        await settle(until: { page.labels().contains("12 new messages") })
        try page.screen.press("12 new messages")
        await settle(until: { page.phone.chat.following.isOn })
        #expect(page.phone.chat.following == ChatFollowing())
        #expect(abs(list.list.contentOffset.y + list.list.bounds.height - list.list.contentSize.height) < 1)
        await page.screen.rest()
        #expect(!page.labels().contains { $0.contains("new message") })
    }

    @Test func aNoticeIsSentAwayAndHadBack() async throws {
        let page = try await ChatPhone()
        defer { page.close() }
        await page.show(Sample.state(rows(3), notices: [Sample.pin(rows(1)[0])]))
        try page.screen.press("Dismiss")
        await settle(until: { page.labels().contains("Undo") })
        try page.screen.press("Undo")
        #expect(page.chat.asked == ["dismiss pin:m0", "undo pin:m0"])
    }

    @Test func messagesBeginBelowWhatStandsAboveThem() async throws {
        let page = try await ChatPhone()
        defer { page.close() }
        await page.show(Sample.state(rows(50)))
        #expect(page.list?.edges.top == 12)
        let line = try #require(page.list).list.contentSize.height
        await page.show(Sample.state(rows(50), notices: [Sample.pin(rows(1)[0])]))
        await settle(until: { (page.list?.edges.top ?? 0) > 80 })
        #expect(try #require(page.list).list.contentSize.height > line + 70)
    }

    @Test func whatWaitsForItsPageSaysSo() async throws {
        let page = try await ChatPhone()
        defer { page.close() }
        await page.show(Sample.state([]))
        let controls = page.screen.controls()
        for name in ["Sign in to chat", "Chat settings"] {
            let control = try #require(controls.first { $0.label == name })
            #expect(control.value == "Not available yet")
        }
    }

    @Test func anotherStreamHasAListOfItsOwn() async throws {
        let page = try await ChatPhone()
        defer { page.close() }
        await page.show(Sample.state(rows(50)))
        let list = try #require(page.list)
        list.list.contentOffset.y = 200
        list.scrolled()
        page.phone.watch.close()
        await settle(until: { page.list == nil })
        page.phone.live.onWatch(sampleStream())
        await settle(until: { page.list != nil && page.chat.isFollowed })
        #expect(page.list?.rows.isEmpty == true || page.phone.chat.following.isOn)
    }
}
