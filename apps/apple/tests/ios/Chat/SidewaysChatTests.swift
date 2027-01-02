import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// Chat on a phone that lies sideways: beside the picture, over it or hidden.
@MainActor
@Suite(.serialized)
struct SidewaysChatTests {
    private typealias Sample = SampleChat

    private let screen = WatchPage.sideways
    private let insets = EdgeInsets(top: 0, leading: 62, bottom: 20, trailing: 62)

    private func rows(_ count: Int) -> [Sample.Row] {
        (0..<count).map { Sample.row("m\($0)", Sample.everybody[$0 % 8], [Sample.text("message \($0)")]) }
    }

    private func column(_ change: (inout ChatChoices) -> Void = { _ in }) -> ChatColumn? {
        var choices = ChatChoices()
        change(&choices)
        return ChatColumn(choices, on: screen)
    }

    // MARK: Measures

    @Test func thePictureAlwaysKeepsMoreThanHalf() throws {
        #expect(column()?.width == 324)
        #expect(ChatColumn(ChatChoices(), on: CGSize(width: 667, height: 375))?.width == 250)
        #expect(column { $0.sidewaysWidth = 900 }?.width == 393)
        #expect(column { $0.sidewaysWidth = 10 }?.width == 240)
        #expect(column { $0.sideways = .hidden } == nil)
        #expect(ChatColumn(ChatChoices(), on: WatchPage.upright) == nil)
    }

    @Test func aPictureBesideChatStandsInTheRoomThatIsLeft() throws {
        let beside = VideoPlace.preview(on: screen, insets: insets, beside: column())
        #expect(beside == CGRect(x: 62, y: 63.75, width: 488, height: 274.5))
        let over = try #require(column { $0.sideways = .over })
        #expect(VideoPlace.frame(on: screen, insets: insets, beside: over).size == screen)
    }

    @Test func aHeldEdgeFollowsTheFingerAndStopsAtTheLimits() {
        var held = HeldWidth(324, limits: 240...393)
        var limits: [Bool] = []
        for way in [-20, -100, -110, 30, 84, 200] { limits.append(held.move(CGFloat(way))) }
        #expect(limits == [false, true, false, false, true, false])
        #expect(held.width == 240)
        _ = held.move(0)
        #expect(held.width == 324)
    }

    @Test func onlyTheCameraNeedsAllTheRoomAtTheRight() {
        #expect(ChatRoom.beside(insets, cameraIsRight: false).trailing == 38)
        #expect(ChatRoom.beside(insets, cameraIsRight: true).trailing == 62)
        #expect(ChatRoom.beside(EdgeInsets(), cameraIsRight: false).trailing == 14)
    }

    // MARK: The page

    @Test func theButtonTakesChatOverThePictureThenAwayThenBack() async throws {
        let page = try await ChatPhone(size: screen)
        defer { page.close() }
        await page.play()
        await page.show(Sample.state(rows(50)))
        #expect(page.list?.bounds.width == 300)
        #expect(page.labels().contains("Sign in to chat"))

        try page.screen.press("Chat over the video")
        await settle(until: { page.labels().contains("Hide chat") })
        #expect(page.chat.isFollowed && page.list != nil)
        try page.screen.press("Hide chat")
        await settle(until: { page.list == nil && !page.chat.isFollowed })
        #expect(page.list == nil && !page.chat.isFollowed)
        try page.screen.press("Show chat")
        await settle(until: { page.list != nil && page.chat.isFollowed })
        #expect(page.list != nil && page.chat.isFollowed)
        #expect(page.phone.chat.choices.sideways == .beside)
    }

    @Test func chatKeepsItsPlaceWhileThePhoneTurns() async throws {
        let page = try await ChatPhone()
        defer { page.close() }
        await page.play()
        await page.show(Sample.state(rows(50)))
        let list = try #require(page.list)
        list.list.contentOffset.y = 200
        list.scrolled()
        let places = try #require(list.list.collectionViewLayout as? ChatPlaces)
        let first = places.first(below: 200)
        await page.turn(screen)
        #expect(page.list === list)
        #expect(places.first(below: list.list.contentOffset.y) == first)
        #expect(!page.phone.chat.following.isOn)
    }

    @Test func overThePictureTheFieldComesAndGoesWithTheControls() async throws {
        let page = try await ChatPhone(size: screen, sideways: .OVER)
        defer { page.close() }
        await page.play()
        await page.show(Sample.state(rows(50)))
        #expect(page.labels().contains("Sign in to chat"))
        await page.play(controls: false)
        await settle(until: { page.list?.bounds.height == screen.height })
        #expect(!page.labels().contains("Sign in to chat"))
        #expect(page.list?.bounds.height == screen.height)
    }

    @Test func voiceOverMakesChatWider() async throws {
        let page = try await ChatPhone(size: screen)
        defer { page.close() }
        await page.play()
        await page.show(Sample.state(rows(3)))
        #expect(page.screen.controls().first { $0.label == "Width of chat" }?.value == "37 percent")
        page.screen.controls().first { $0.label == "Width of chat" }?.step(up: true)
        await settle(until: { page.phone.chat.choices.sidewaysWidth != nil })
        #expect(page.phone.chat.choices.sidewaysWidth == 348)
        await settle(until: { page.list?.bounds.width == 324 })
        #expect(page.list?.bounds.width == 324)
    }
}
