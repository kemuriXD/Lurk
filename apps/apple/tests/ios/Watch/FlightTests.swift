import LurkShared
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// The preview on its way between the list and the player, by a clock that waits for each look.
@MainActor
struct FlightTests {
    private static let video = CGRect(x: 0, y: 62, width: 402, height: 226)
    private static let pressed = 3
    private let feed = FakeWatchFeed()
    private let list: FakeFeed
    private let streams: [Lurk.core.model.Stream]
    private let player = LurkPlayer(engine: FakeEngine())
    private let clock = HandClock()

    init() {
        streams = (0..<30).map {
            sampleStream(
                "Channel\($0)", viewers: Int64(9000 - $0),
                picture: $0 == Self.pressed ? "file:///pictures/red.png" : nil)
        }
        list = FakeFeed(liveState(streams))
    }

    private func page() async throws -> (PhoneModel, Screen) {
        let phone = PhoneModel(
            live: LiveModel(feed: list, now: { [clock] in clock.instantNow }),
            watch: WatchModel(feed: feed, player: player),
            flight: PreviewFlight(clock: clock, lessMotion: { false })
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

    private func place(_ phone: PhoneModel) -> CGRect { phone.flight.look().frame(over: Self.video) }

    private func has(_ label: String, _ screen: Screen) -> Bool {
        screen.controls().contains { $0.label.hasPrefix(label) }
    }

    private func land(_ phone: PhoneModel) async {
        clock.move(by: 1)
        await settle(until: { !phone.flight.isFlying }, for: 20)
        #expect(!phone.flight.isFlying)
    }

    /// Whether the picture gets to where `met` wants it, as soon as it has been drawn.
    private func isSeen(_ screen: Screen, _ met: (CGRect) -> Bool) async -> Bool {
        func isThere() -> Bool { (try? red(screen)).flatMap { $0 }.map(met) ?? false }
        await settle(until: isThere, for: 20)
        return isThere()
    }

    private func press(_ phone: PhoneModel) throws {
        phone.live.open(try #require(phone.live.snapshot.rows.dropFirst(Self.pressed).first))
    }

    @Test func thePhoneOpensAndClosesInLessTime() {
        let flight = PhoneModel(live: LiveModel(feed: list), watch: WatchModel(feed: feed, player: player)).flight
        let start = Date(timeIntervalSince1970: 1_800_000_000)
        let card = CGRect(x: 20, y: 500, width: 132, height: 74)
        flight.open(from: card, picture: nil, channel: "a", at: start)
        #expect(flight.look(at: start + 0.23).frame(over: Self.video) != Self.video)
        #expect(flight.look(at: start + 0.24).frame(over: Self.video) == Self.video)
        flight.close(to: card, at: start + 1)
        #expect(flight.look(at: start + 1.23).frame(over: Self.video) != card)
        #expect(flight.look(at: start + 1.24).frame(over: Self.video) == card)
        flight.forget()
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
        for _ in 0..<4 {
            clock.move(by: 0.06)
            let place = place(phone)
            // Its sides are looked for above the Follow button, whose glass takes on the colour.
            let upper = Int(place.minY.rounded(.up))..<Int(place.midY)
            func isThere() -> Bool {
                guard let top = try? red(screen)?.minY, let sides = try? screen.window.red(rows: upper) else {
                    return false
                }
                return abs(top - place.minY) <= 3 && abs(sides.minX - place.minX) <= 3
                    && abs(sides.maxX - place.maxX) <= 3
            }
            await settle(until: isThere, for: 20)
            #expect(isThere(), "\(place), not \(String(describing: try? screen.window.red(rows: upper)))")
        }
        #expect(place(phone).width > card.width + 40)
        await land(phone)
        #expect(phone.flight.progress == 1)
        #expect(await isSeen(screen) { $0.width > 390 })
    }

    @Test func backHalfwayTurnsRoundFromThereAndLeavesNothingPlaying() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        let card = try #require(try red(screen))
        try press(phone)
        clock.move(by: 0.16)
        await settle(until: { has("Close stream", screen) }, for: 20)
        let close = try screen.control("Close stream")
        let before = place(phone)
        #expect(before.minY < card.minY && before.minY > Self.video.minY)
        #expect(close.press())
        #expect(place(phone) == before)
        #expect(feed.asked == ["open Channel3", "close"])
        #expect(phone.flight.isFlying && !phone.flight.isOpen)
        await land(phone)
        #expect(!phone.watch.isOpen)
        #expect(player.current == nil && player.previous == nil)
        #expect(await isSeen(screen) { abs($0.minY - card.minY) <= 2 && abs($0.width - card.width) <= 2 })
        #expect(screen.controls().contains { $0.label.hasPrefix("Channel0") })
        #expect(!screen.controls().contains { $0.label == "Close stream" })
    }

    @Test func aCardThatHasGoneMeansAFade() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        await land(phone)
        list.push(liveState(streams.enumerated().filter { $0.offset != Self.pressed }.map(\.element)))
        phone.watch.close()
        clock.move(by: 0.05)
        // The list says so only once it is followed again.
        await settle(until: { phone.flight.look(at: clock.now + 0.2).preview == 0 }, for: 20)
        let place = place(phone)
        clock.move(by: 0.05)
        #expect(phone.flight.isFlying)
        #expect(self.place(phone) == place)
        await land(phone)
        #expect(phone.flight.progress == 0)
    }

    @Test func aRefreshThatLeavesTheRowWhereItIsDoesNotDisturbIt() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        await land(phone)
        list.push(liveState(Array(streams.dropLast())))
        phone.watch.close()
        await settle(until: { phone.live.snapshot.rows.count == 29 }, for: 20)
        await settle(for: 0.5)
        clock.move(by: 0.16)
        #expect(phone.flight.isFlying)
        #expect(phone.flight.look().preview == 1)
        #expect(place(phone) != Self.video)
    }

    @Test func aSecondPressDuringTheFlightDoesNothing() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        clock.move(by: 0.08)
        phone.live.open(try #require(phone.live.snapshot.rows.first))
        phone.live.onWatch(streams[0])
        #expect(feed.asked == ["open Channel3"])
        #expect(phone.watch.snapshot?.channel.name == "Channel3")
        await settle(until: { !has("Channel0", screen) }, for: 20)
        #expect(!has("Channel0", screen))
    }

    @Test func theNextPressNeverWaitsForTheWayBack() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        await land(phone)
        phone.watch.close()
        clock.move(by: 0.05)
        // Until the list is drawn as one that takes a press.
        await settle(until: { has("Channel1,", screen) && !has("Close stream", screen) }, for: 20)
        let row = try #require(screen.controls().first { $0.label.hasPrefix("Channel1,") })
        #expect(row.press())
        #expect(phone.watch.snapshot?.channel.name == "Channel1")
        #expect(phone.flight.isOpen && phone.flight.channel == phone.watch.snapshot?.channel.id)
    }

    @Test func noListIsDrawnOnceItHasLanded() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        await land(phone)
        func isEmpty() throws -> Bool {
            let image = try #require(screen.window.picture(scale: 1).cgImage)
            // Under the channel and above the line to write in, where a chat without messages is empty.
            let below = try #require(image.cropping(to: CGRect(x: 0, y: 400, width: 402, height: 350)))
            return Set(try colours(below)).count == 1
        }
        await settle(until: { (try? isEmpty()) == true }, for: 20)
        #expect(try isEmpty())
    }

    @Test func thePictureStaysUntilTheFirstFrame() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        for _ in 0..<8 {
            #expect(try red(screen) != nil)
            clock.move(by: 0.05)
            await settle(for: 0.1)
        }
        await land(phone)
        #expect(await isSeen(screen) { $0.width > 390 })
        feed.push(watchState(streams[Self.pressed], controls: false))
        await settle(until: { phone.watch.hasPlayed }, for: 20)
        func isGone() throws -> Bool { try red(screen)?.width ?? 0 < 390 }
        await settle(until: { (try? isGone()) == true }, for: 20)
        #expect(try isGone())
    }

    @Test func turnedSidewaysItStillLands() async throws {
        let (phone, screen) = try await page()
        defer { screen.close() }
        try press(phone)
        clock.move(by: 0.1)
        screen.window.frame = CGRect(x: 0, y: 0, width: 874, height: 402)
        screen.window.layoutIfNeeded()
        // Between the buttons: the glass of one at the picture's edge takes on its colour.
        let between = 180..<220
        // Never wider than where it lands, so that it doesn't jump there.
        var widest: CGFloat = 0
        for _ in 0..<10 {
            #expect(phone.flight.isFlying)
            await settle(for: 0.1)
            widest = max(widest, try screen.window.red(rows: between)?.width ?? 0)
            clock.move(by: 0.02)
        }
        await land(phone)
        func hasLanded() throws -> Bool {
            guard let landed = try screen.window.red(rows: between) else { return false }
            return abs(landed.midX - 437) <= 2 && abs(landed.width - 715) <= 4
        }
        await settle(until: { (try? hasLanded()) == true }, for: 20)
        #expect(try hasLanded())
        #expect(widest > 0 && widest <= 717)
        // The way back would lead to a list that still lies upright.
        phone.watch.close()
        #expect(phone.flight.look(at: clock.now + 0.05).preview < 1)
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
