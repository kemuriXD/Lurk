import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// The preview on its way between a card and the video of the TV app, ten times slower than for a viewer.
@MainActor
struct TVFlightTests {
    private static let screen = CGRect(x: 0, y: 0, width: 1920, height: 1080)
    private let feed = FakeWatchFeed()
    private let list: FakeFeed
    private static let red = 6
    private let streams: [Lurk.core.model.Stream]
    private let ids: [String]
    private let player: LurkPlayer
    private let watch: WatchModel

    init() {
        streams = (0..<20).map {
            sampleStream(
                "Channel\($0)", viewers: Int64(9000 - $0), picture: $0 == Self.red ? "file:///pictures/red.png" : nil
            )
        }
        player = LurkPlayer(engine: FakeEngine())
        watch = WatchModel(feed: feed, player: player)
        list = FakeFeed(liveState(streams))
        ids = streams.map { StreamRowModel($0).id }
    }

    /// The app with the focus on the card at `index`.
    private func page(on index: Int, pace: Double = 10) async throws -> (TVModel, TVScreen) {
        let model = TVModel(list, flight: PreviewFlight(pace: pace, lessMotion: { false }))
        model.watches(with: watch)
        model.openingEnded()
        let pictures = Pictures { _ in await plainPicture(width: 320, height: 180, colour: .red) }
        let screen = try TVScreen(
            TVRoot(model: model) { TVStream(watch: watch) }.environment(\.pictures, pictures)
        )
        await settle(until: { model.wish.number > 0 })
        await settle(for: 0.5)
        model.focusMoved(to: model.wish.spot)
        model.focusMoved(to: .card(ids[index]))
        await settle(for: 0.3)
        await scrolled(to: index, model)
        return (model, screen)
    }

    /// Waits until the card at `index` has stood still for a while.
    private func scrolled(to index: Int, _ model: TVModel) async {
        var last: CGRect?
        var still = 0
        await settle(
            until: {
                let now = model.places.frame(of: model.onPage.place(of: ids[index]))
                still = now != nil && now == last ? still + 1 : 0
                last = now
                return still > 20
            }, for: 5)
    }

    private func press(_ index: Int, _ model: TVModel) { model.open(StreamRowModel(streams[index])) }

    private func place(_ model: TVModel) -> CGRect { model.flight.look(at: .now).frame(over: Self.screen) }

    @Test func opensFromTheCardThatWasPressed() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        #expect(feed.asked == ["open \(streams[1].displayName)"])
        #expect(model.flight.isFlying)
        let card = try #require(model.flight.card)
        let column = Tokens.Space.TV.cardStep.onTV
        #expect(abs(card.minX - (Tokens.Space.TV.contentStart.onTV + column)) < 1)
        #expect(abs(card.minY - Tokens.Space.TV.firstRow.onTV) < 1)
        #expect(abs(card.width - Tokens.Space.TV.pictureWidth.onTV) < 1)
        #expect(abs(card.height - Tokens.Space.TV.pictureHeight.onTV) < 1)
    }

    @Test func backHalfwayTurnsRoundFromThereAndLeavesNothingPlaying() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        await settle(for: 1.6)
        let before = place(model)
        watch.close()
        #expect(abs(place(model).width - before.width) < 60)
        #expect(model.flight.isFlying && !model.flight.isOpen)
        #expect(feed.asked.last == "close")
        await settle(until: { !model.flight.isFlying }, for: 5)
        #expect(model.flight.progress == 0)
        #expect(player.current == nil && player.previous == nil)
    }

    /// The system would close the app if Back came before the stream has the focus.
    @Test func backCountsBeforeTheStreamHasTheFocus() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        let back = try #require(model.back)
        back()
        #expect(!watch.isOpen && !model.isWatching)
    }

    @Test func aCardThatHasGoneMeansAFade() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        await settle(until: { !model.flight.isFlying }, for: 5)
        // It shows another channel after a switch, and the card is still the first one's.
        watch.open(streams[7])
        watch.close()
        #expect(model.flight.isFlying)
        await settle(for: 0.5)
        #expect(place(model) == Self.screen)
        #expect(model.flight.look(at: .now).preview < 1)
    }

    @Test func aCardThatGoesOnTheWayBackMeansAFadeFromThere() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        await settle(until: { !model.flight.isFlying }, for: 5)
        list.push(liveState(streams.enumerated().filter { $0.offset != 1 }.map(\.element)))
        watch.close()
        await settle(for: 0.6)
        let before = place(model)
        await settle(for: 0.2)
        #expect(model.flight.isFlying)
        #expect(place(model) == before)
    }

    @Test func aSecondPressDuringTheFlightDoesNothing() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        await settle(for: 0.5)
        press(2, model)
        #expect(model.flight.isFlying)
        #expect(feed.asked == ["open \(streams[1].displayName)"])
        #expect(model.flight.channel == ids[1])
    }

    @Test func noListIsDrawnOnceItHasLanded() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        await settle(for: 0.8)
        // On the way it can still be seen.
        let list = model.flight.look(at: .now).list
        #expect(list > 0 && list < 1)
        await settle(until: { !model.flight.isFlying }, for: 5)
        #expect(model.flight.look(at: .now).list == 0)
    }

    @Test func theFocusIsOnTheCardAfterwards() async throws {
        let (model, screen) = try await page(on: 6)
        defer { screen.close() }
        press(6, model)
        let card = try #require(model.flight.card)
        await settle(until: { !model.flight.isFlying }, for: 5)
        watch.close()
        let back = try #require(model.flight.card)
        #expect(abs(back.minX - card.minX) < 1 && abs(back.minY - card.minY) < 1 && back.size == card.size)
        #expect(model.wish.spot == .card(ids[6]))
        #expect(model.canFocus(.card(ids[6])))
        #expect(model.flight.isFlying && model.flight.card != nil)
        // The next press counts, whether the preview is back or not.
        model.focusMoved(to: .card(ids[6]))
        model.focusMoved(to: .card(ids[5]))
        press(5, model)
        #expect(model.isWatching && model.flight.channel == ids[5])
    }

    /// Where it is seen, not only where it is said to be.
    @Test func whatIsSeenLeavesTheCardAndComesBackToIt() async throws {
        let (model, screen) = try await page(on: Self.red)
        defer { screen.close() }
        let card = try #require(try screen.window.red())
        press(Self.red, model)
        // With the focus the card is lifted, and at first it is seen around the preview.
        await settle(until: { place(model).contains(card) })
        #expect(model.flight.isFlying)
        #expect(try isSeen(model, screen, over: card))
        await settle(until: { !model.flight.isFlying }, for: 5)
        watch.close()
        // Until the card, which is lifted again, comes out from behind the preview.
        var looks = 0
        while looks < 4, try isSeen(model, screen, over: card) {
            looks += 1
            await settle(for: 0.3)
        }
        #expect(looks > 1)
        await settle(until: { !model.flight.isFlying }, for: 5)
        await settle(for: 0.3)
        let end = try #require(try screen.window.red())
        #expect(abs(end.midX - card.midX) < 3 && abs(end.midY - card.midY) < 3)
    }

    /// Whether the preview still covers the card, and if so, that it is seen where it is said to be. It goes on moving
    /// while the picture is taken.
    private func isSeen(_ model: TVModel, _ screen: TVScreen, over card: CGRect) throws -> Bool {
        let before = place(model)
        let seen = try #require(try screen.window.red())
        let after = place(model)
        guard before.contains(card), after.contains(card) else { return false }
        for side in [\CGRect.minX, \.maxX, \.minY, \.maxY] {
            let range = [before[keyPath: side], after[keyPath: side]]
            #expect(
                seen[keyPath: side] > (range.min() ?? 0) - 12 && seen[keyPath: side] < (range.max() ?? 0) + 12,
                "\(seen), not between \(before) and \(after)"
            )
        }
        return true
    }

    /// What lies behind something else can't be seen on the way if it can't be seen before.
    @Test func theListFadesAsOne() async throws {
        let flight = PreviewFlight(pace: 10, lessMotion: { false })
        let page = ZStack {
            Color.red
            Color.black
        }
        let screen = try TVScreen(page.fades(behind: flight).background(.black))
        defer { screen.close() }
        flight.open(from: CGRect(x: 0, y: 0, width: 100, height: 100), picture: nil, channel: "one")
        await settle(until: { flight.look(at: .now).list < 0.7 })
        #expect((0.2..<0.7).contains(flight.look(at: .now).list))
        #expect(try screen.window.red() == nil)
    }

    @Test func afterALongAbsenceNothingFlies() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        model.startOver()
        #expect(!model.flight.isFlying && !model.flight.isOpen)
        #expect(model.flight.look(at: .now).list == 1)
    }
}
