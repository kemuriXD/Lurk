import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// The preview on its way between a card and the video of the TV app, by a clock that waits for each look.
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
    private let chat: TVChatModel
    private let clock = HandClock()

    init() {
        streams = (0..<20).map {
            sampleStream(
                "Channel\($0)", viewers: Int64(9000 - $0), picture: $0 == Self.red ? "file:///pictures/red.png" : nil
            )
        }
        player = LurkPlayer(engine: FakeEngine())
        watch = WatchModel(feed: feed, player: player)
        chat = TVChatModel(chat: ChatModel(feed: FakeChatFeed()))
        list = FakeFeed(liveState(streams))
        ids = streams.map { StreamRowModel($0).id }
    }

    /// The app with the focus on the card at `index`.
    private func page(on index: Int) async throws -> (TVModel, TVScreen) {
        let model = TVModel(list, flight: PreviewFlight(clock: clock, lessMotion: { false }))
        model.watches(with: watch, chat: chat)
        model.openingEnded()
        let pictures = Pictures { _ in await plainPicture(width: 320, height: 180, colour: .red) }
        let screen = try TVScreen(
            TVRoot(model: model) { TVStream(watch: watch, chat: chat) }.environment(\.pictures, pictures)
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
        _ = await rest { model.places.frame(of: model.onPage.place(of: ids[index])) }
    }

    /// Where `place` is once it has stayed the same for a while.
    private func rest(_ place: () -> CGRect?) async -> CGRect? {
        var last: CGRect?
        var since = ContinuousClock.now
        await settle(
            until: {
                let now = place()
                if now == nil || now != last { since = .now }
                last = now
                return ContinuousClock.now - since > .milliseconds(500)
            }, for: 20)
        return last
    }

    private func press(_ index: Int, _ model: TVModel) { model.open(StreamRowModel(streams[index])) }

    private func place(_ model: TVModel) -> CGRect { model.flight.look().frame(over: Self.screen) }

    private func land(_ model: TVModel) async {
        clock.move(by: 1)
        await settle(until: { !model.flight.isFlying }, for: 20)
        #expect(!model.flight.isFlying)
    }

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
        clock.move(by: 0.16)
        let before = place(model)
        watch.close()
        #expect(place(model) == before)
        #expect(model.flight.isFlying && !model.flight.isOpen)
        #expect(feed.asked.last == "close")
        await land(model)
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
        await land(model)
        // It shows another channel after a switch, and the card is still the first one's.
        watch.open(streams[7])
        watch.close()
        #expect(model.flight.isFlying)
        clock.move(by: 0.05)
        #expect(place(model) == Self.screen)
        #expect(model.flight.look().preview < 1)
    }

    @Test func aCardThatGoesOnTheWayBackMeansAFadeFromThere() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        await land(model)
        list.push(liveState(streams.enumerated().filter { $0.offset != 1 }.map(\.element)))
        watch.close()
        clock.move(by: 0.06)
        // The list says so only once it is followed again.
        await settle(until: { model.flight.look(at: clock.now + 0.2).preview == 0 }, for: 20)
        let before = place(model)
        clock.move(by: 0.05)
        #expect(model.flight.isFlying)
        #expect(place(model) == before)
    }

    @Test func aSecondPressDuringTheFlightDoesNothing() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        clock.move(by: 0.05)
        press(2, model)
        #expect(model.flight.isFlying)
        #expect(feed.asked == ["open \(streams[1].displayName)"])
        #expect(model.flight.channel == ids[1])
    }

    @Test func noListIsDrawnOnceItHasLanded() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        clock.move(by: 0.08)
        // On the way it can still be seen.
        let list = model.flight.look().list
        #expect(list > 0 && list < 1)
        await land(model)
        #expect(model.flight.look().list == 0)
    }

    @Test func theFocusIsOnTheCardAfterwards() async throws {
        let (model, screen) = try await page(on: 6)
        defer { screen.close() }
        press(6, model)
        let card = try #require(model.flight.card)
        await land(model)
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
        // Its box reaches below the preview on the way and takes on the colour of that.
        chat.isOn = false
        let (model, screen) = try await page(on: Self.red)
        defer { screen.close() }
        let card = try #require(await rest { seen(screen) })
        // The system lifts the card with the focus by up to this much, and then it is seen around the preview.
        let lifted = card.insetBy(dx: -34, dy: -34)
        press(Self.red, model)
        #expect(await looks(screen, model, around: lifted) >= 3)
        await land(model)
        watch.close()
        #expect(await looks(screen, model, around: lifted) >= 4)
        await land(model)
        // Looked for right away: nobody has moved the focus of the system here, and later it scrolls to where that is.
        func isBack() -> Bool {
            guard let back = seen(screen) else { return false }
            return back.insetBy(dx: -2, dy: -2).contains(card) && lifted.contains(back)
        }
        await settle(until: isBack, for: 20)
        #expect(isBack(), "\(String(describing: seen(screen))), not \(card)")
    }

    /// Goes nearly all the way and looks on it, as long as the preview hides the lifted card. Returns how often.
    private func looks(_ screen: TVScreen, _ model: TVModel, around lifted: CGRect) async -> Int {
        var looks = 0
        for _ in 0..<7 {
            #expect(model.flight.isFlying)
            let place = place(model)
            if place.contains(lifted) {
                looks += 1
                #expect(await isSeen(screen, at: place), "\(place), not \(String(describing: seen(screen)))")
            }
            clock.move(by: 0.04)
        }
        return looks
    }

    private func seen(_ screen: TVScreen) -> CGRect? { (try? screen.window.red()).flatMap { $0 } }

    /// As soon as it has been drawn. The glass around it takes on a little of its colour.
    private func isSeen(_ screen: TVScreen, at place: CGRect) async -> Bool {
        func isThere() -> Bool {
            guard let seen = seen(screen) else { return false }
            return [\CGRect.minX, \.maxX, \.minY, \.maxY].allSatisfy {
                abs(seen[keyPath: $0] - place[keyPath: $0]) < 12
            }
        }
        await settle(until: isThere, for: 20)
        return isThere()
    }

    /// What lies behind something else can't be seen on the way if it can't be seen before.
    @Test func theListFadesAsOne() async throws {
        let flight = PreviewFlight(clock: clock, lessMotion: { false })
        let page = ZStack {
            Color.red
            Color.black
        }
        let screen = try TVScreen(page.fades(behind: flight).background(.black))
        defer { screen.close() }
        flight.open(from: CGRect(x: 0, y: 0, width: 100, height: 100), picture: nil, channel: "one")
        clock.move(by: 0.16)
        #expect(abs(flight.look().list - 0.5) < 0.01)
        await settle(for: 0.3)
        #expect(try screen.window.red() == nil)
    }

    @Test func afterALongAbsenceNothingFlies() async throws {
        let (model, screen) = try await page(on: 1)
        defer { screen.close() }
        press(1, model)
        model.startOver()
        #expect(!model.flight.isFlying && !model.flight.isOpen)
        #expect(model.flight.look().list == 1)
    }
}
