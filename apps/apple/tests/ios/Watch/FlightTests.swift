import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// The preview on its way between the list and the player, ten times slower than for a viewer.
@MainActor
struct FlightTests {
    private static let video = CGRect(x: 0, y: 62, width: 402, height: 226)
    private static let pressed = 3
    private let feed = FakeWatchFeed()
    private let list: FakeFeed
    private let streams: [Lurk.core.model.Stream]
    private let player = LurkPlayer(engine: FakeEngine())

    init() {
        streams = (0..<30).map {
            sampleStream(
                "Channel\($0)", viewers: Int64(9000 - $0),
                picture: $0 == Self.pressed ? "file:///pictures/red.png" : nil)
        }
        list = FakeFeed(liveState(streams))
    }

    private func page(pace: Double = 10) async throws -> (PhoneModel, Screen) {
        let phone = PhoneModel(
            live: LiveModel(feed: list), watch: WatchModel(feed: feed, player: player),
            flight: PreviewFlight(pace: pace, lessMotion: { false })
        )
        phone.openingEnded()
        let pictures = Pictures { _ in await plainPicture(width: 320, height: 180, colour: .red) }
        let screen = try Screen(PhoneRoot(model: phone).environment(\.pictures, pictures))
        await settle(until: { phone.live.snapshot.rows.count == 30 })
        await settle(until: { (try? red(screen)) != nil }, for: 20)
        await settle(for: 0.3)
        return (phone, screen)
    }

    private func red(_ screen: Screen) throws -> CGRect? { try screen.window.red() }

    private func press(_ phone: PhoneModel) throws {
        phone.live.open(try #require(phone.live.snapshot.rows.dropFirst(Self.pressed).first))
    }

    @Test func opensFromTheCardThatWasPressed() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        let card = try #require(try red(screen))
        try press(phone)
        #expect(feed.asked == ["open Channel3"])
        let start = try #require(phone.flight.card)
        #expect(abs(start.minX - card.minX) <= 2 && abs(start.minY - card.minY) <= 2)
        #expect(abs(start.width - card.width) <= 3 && abs(start.height - card.height) <= 3)
        var before = card
        for _ in 0..<4 {
            await settle(for: 0.4)
            let now = try #require(try red(screen))
            #expect(now.width >= before.width && now.minY <= before.minY, "\(before) \(now)")
            before = now
        }
        #expect(before.width > card.width + 40)
        await settle(until: { !phone.flight.isFlying }, for: 5)
        await settle(for: 0.2)
        #expect(phone.flight.progress == 1)
        #expect(try red(screen)?.width ?? 0 > 390)
    }

    @Test func backHalfwayTurnsRoundFromThereAndLeavesNothingPlaying() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        let card = try #require(try red(screen))
        try press(phone)
        await settle(for: 1.6)
        // Found before it is looked where the preview is: the search takes its time, and the preview flies on.
        let close = try screen.control("Close stream")
        let before = phone.flight.look(at: .now).frame(over: Self.video)
        #expect(close.press())
        let after = phone.flight.look(at: .now).frame(over: Self.video)
        #expect(abs(before.minY - after.minY) < 25)
        #expect(feed.asked == ["open Channel3", "close"])
        #expect(phone.flight.isFlying && !phone.flight.isOpen)
        await settle(until: { !phone.flight.isFlying }, for: 5)
        await settle(for: 0.2)
        #expect(!phone.watch.isOpen)
        #expect(player.current == nil && player.previous == nil)
        let end = try #require(try red(screen))
        #expect(abs(end.minY - card.minY) <= 2 && abs(end.width - card.width) <= 2)
        #expect(screen.controls().contains { $0.label.hasPrefix("Channel0") })
        #expect(!screen.controls().contains { $0.label == "Close stream" })
    }

    @Test func aCardThatHasGoneMeansAFade() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        await settle(until: { !phone.flight.isFlying }, for: 5)
        list.push(liveState(streams.enumerated().filter { $0.offset != Self.pressed }.map(\.element)))
        phone.watch.close()
        // The list says so only once it is followed again.
        await settle(for: 0.5)
        let place = phone.flight.look(at: .now).frame(over: Self.video)
        await settle(for: 0.3)
        #expect(phone.flight.isFlying)
        #expect(phone.flight.look(at: .now).frame(over: Self.video) == place)
        await settle(until: { !phone.flight.isFlying }, for: 5)
        #expect(phone.flight.progress == 0)
    }

    @Test func aRefreshThatLeavesTheRowWhereItIsDoesNotDisturbIt() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        await settle(until: { !phone.flight.isFlying }, for: 5)
        list.push(liveState(Array(streams.dropLast())))
        phone.watch.close()
        await settle(for: 1)
        #expect(phone.flight.look(at: .now).preview == 1)
        #expect(phone.flight.look(at: .now).frame(over: Self.video) != Self.video)
    }

    @Test func aSecondPressDuringTheFlightDoesNothing() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        await settle(for: 0.8)
        phone.live.open(try #require(phone.live.snapshot.rows.first))
        phone.live.onWatch(streams[0])
        #expect(feed.asked == ["open Channel3"])
        #expect(phone.watch.snapshot?.channel.name == "Channel3")
        #expect(!screen.controls().contains { $0.label.hasPrefix("Channel0") })
    }

    @Test func theNextPressNeverWaitsForTheWayBack() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        await settle(until: { !phone.flight.isFlying }, for: 5)
        phone.watch.close()
        await settle(for: 0.5)
        let row = try #require(screen.controls().first { $0.label.hasPrefix("Channel1,") })
        #expect(row.press())
        #expect(phone.watch.snapshot?.channel.name == "Channel1")
        #expect(phone.flight.isOpen && phone.flight.channel == phone.watch.snapshot?.channel.id)
    }

    @Test func noListIsDrawnOnceItHasLanded() async throws {
        let (phone, screen) = try await page(pace: 1)
        defer { screen.close() }
        try press(phone)
        await settle(until: { !phone.flight.isFlying }, for: 5)
        await settle(for: 0.3)
        let image = try #require(screen.window.picture(scale: 1).cgImage)
        let below = try #require(image.cropping(to: CGRect(x: 0, y: 400, width: 402, height: 474)))
        #expect(Set(try colours(below)).count == 1)
    }

    @Test func thePictureStaysUntilTheFirstFrame() async throws {
        let (phone, screen) = try await page(pace: 1)
        defer { screen.close() }
        try press(phone)
        for _ in 0..<8 {
            #expect(try red(screen) != nil)
            await settle(for: 0.1)
        }
        #expect(!phone.flight.isFlying)
        #expect(try red(screen)?.width ?? 0 > 390)
        feed.push(watchState(streams[Self.pressed], controls: false))
        await settle(until: { phone.watch.hasPlayed })
        await settle(for: 0.4)
        #expect(try red(screen)?.width ?? 0 < 390)
    }

    @Test func turnedSidewaysItStillLands() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        await settle(for: 1)
        screen.window.frame = CGRect(x: 0, y: 0, width: 874, height: 402)
        screen.window.layoutIfNeeded()
        // Between the buttons: the glass of one at the picture's edge takes on its colour.
        let between = 180..<220
        // Never wider than where it lands, so that it doesn't jump there.
        var widest: CGFloat = 0
        while phone.flight.isFlying {
            widest = max(widest, try screen.window.red(rows: between)?.width ?? 0)
            await settle(for: 0.1)
        }
        await settle(for: 0.3)
        let landed = try #require(try screen.window.red(rows: between))
        #expect(abs(landed.midX - 437) <= 2 && abs(landed.width - 715) <= 4)
        #expect(widest <= landed.width + 2)
        // The way back would lead to a list that still lies upright.
        phone.watch.close()
        #expect(phone.flight.look(at: .now + 0.5).preview < 1)
    }

    private func colours(_ image: CGImage) throws -> [UInt32] {
        var pixels = [UInt32](repeating: 0, count: image.width * image.height)
        let context = try #require(
            CGContext(
                data: &pixels, width: image.width, height: image.height, bitsPerComponent: 8,
                bytesPerRow: image.width * 4, space: CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            )
        )
        context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        return pixels
    }
}
