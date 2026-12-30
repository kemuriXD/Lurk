import Foundation
import SwiftUI
import Testing

@testable import LurkApple

/// Where the preview is on its way between its card and the player, by the clock.
@MainActor
struct PreviewFlightTests {
    private let start = Date(timeIntervalSince1970: 1_800_000_000)
    private let card = CGRect(x: 20, y: 500, width: 132, height: 74)
    private let video = CGRect(x: 0, y: 62, width: 402, height: 226)

    private func flight(lessMotion: Bool = false) -> PreviewFlight {
        PreviewFlight(lessMotion: { lessMotion })
    }

    private func isNear(_ one: CGFloat, _ other: CGFloat) -> Bool { abs(one - other) < 0.001 }

    @Test func opensFromTheCardThatWasPressed() {
        let flight = flight()
        flight.open(from: card, picture: nil, channel: "a", at: start)
        #expect(flight.isFlying)
        #expect(flight.look(at: start).frame(over: video) == card)
        #expect(flight.look(at: start).list == 1)
        let half = flight.look(at: start + 0.16)
        #expect(isNear(half.frame(over: video).minY, (500 + 62) / 2))
        #expect(isNear(half.frame(over: video).width, (132 + 402) / 2))
        #expect(isNear(half.list, 0.5))
        let end = flight.look(at: start + 0.32)
        #expect(end.frame(over: video) == video)
        #expect(end.list == 0)
        #expect(end.page == 1)
        #expect(end.preview == 1)
    }

    @Test func backHalfwayTurnsRoundFromThere() {
        let flight = flight()
        flight.open(from: card, picture: nil, channel: "a", at: start)
        let before = flight.look(at: start + 0.16)
        flight.close(to: card, at: start + 0.16)
        #expect(flight.look(at: start + 0.16) == before)
        #expect(flight.look(at: start + 0.2).frame(over: video).minY > before.frame(over: video).minY)
        // Half the way takes half the time.
        #expect(flight.look(at: start + 0.31).frame(over: video) != card)
        #expect(flight.look(at: start + 0.32).frame(over: video) == card)
        // And forward again from where that is, if it is the same card.
        let back = flight.look(at: start + 0.24)
        flight.open(from: card, picture: nil, channel: "a", at: start + 0.24)
        #expect(flight.look(at: start + 0.24) == back)
    }

    @Test func anotherCardDuringTheWayBackStartsFromItsOwnPlace() {
        let flight = flight()
        flight.open(from: card, picture: nil, channel: "a", at: start)
        flight.close(to: card, at: start + 0.3)
        let other = card.offsetBy(dx: 0, dy: -100)
        flight.open(from: other, picture: nil, channel: "b", at: start + 0.4)
        #expect(flight.look(at: start + 0.4).frame(over: video) == other)
    }

    @Test func aCardThatHasGoneMeansAFade() {
        let flight = flight()
        flight.open(from: card, picture: nil, channel: "a", at: start)
        flight.close(to: nil, at: start + 1)
        #expect(flight.look(at: start + 1).frame(over: video) == video)
        let half = flight.look(at: start + 1.075)
        #expect(half.frame(over: video) == video)
        #expect(isNear(half.preview, 0.5))
        #expect(isNear(half.list, 0.5))
        #expect(flight.look(at: start + 1.15).preview == 0)
    }

    @Test func aCardThatGoesOnTheWayBackMeansAFadeFromThere() {
        let flight = flight()
        flight.open(from: card, picture: nil, channel: "a", at: start)
        flight.close(to: card, at: start + 1)
        let place = flight.look(at: start + 1.16).frame(over: video)
        flight.lostCard(at: start + 1.16)
        #expect(flight.look(at: start + 1.2).frame(over: video) == place)
        #expect(flight.look(at: start + 1.31).preview == 0)
        #expect(flight.look(at: start + 1.31).list == 1)
    }

    @Test func aSecondPressDuringTheFlightDoesNothing() {
        let flight = flight()
        flight.open(from: card, picture: nil, channel: "a", at: start)
        let look = flight.look(at: start + 0.2)
        flight.open(from: video, picture: nil, channel: "b", at: start + 0.1)
        #expect(flight.look(at: start + 0.2) == look)
        #expect(flight.channel == "a")
    }

    @Test func lessMotionFadesIn150() {
        let flight = flight(lessMotion: true)
        flight.open(from: card, picture: nil, channel: "a", at: start)
        let half = flight.look(at: start + 0.075)
        #expect(half.frame(over: video) == video)
        #expect(isNear(half.preview, 0.5))
        #expect(isNear(half.page, 0.5))
        #expect(flight.look(at: start + 0.15).list == 0)
        flight.close(to: card, at: start + 1)
        #expect(flight.look(at: start + 1.075).frame(over: video) == video)
        #expect(flight.look(at: start + 1.15).list == 1)
    }

    @Test func noListIsDrawnOnceItHasLanded() async {
        let clock = HandClock()
        let flight = PreviewFlight(clock: clock, lessMotion: { false })
        flight.open(from: card, picture: nil, channel: "a")
        #expect(flight.isFlying)
        clock.move(by: 0.33)
        await settle(until: { !flight.isFlying }, for: 20)
        #expect(!flight.isFlying)
        #expect(flight.look().list == 0)
        #expect(flight.progress == 1)
        flight.close(to: card)
        #expect(flight.isFlying)
        clock.move(by: 0.33)
        await settle(until: { !flight.isFlying }, for: 20)
        #expect(!flight.isFlying)
        #expect(flight.look().list == 1)
        #expect(flight.progress == 0)
    }

    /// The way back takes over the clock of the way there.
    @Test func whatEndsLaterDoesNotEndTheNextFlight() async {
        let clock = HandClock()
        let flight = PreviewFlight(clock: clock, lessMotion: { false })
        flight.open(from: card, picture: nil, channel: "a")
        clock.move(by: 0.25)
        flight.close(to: card)
        // The way there would be over by now.
        clock.move(by: 0.12)
        await settle(for: 0.1)
        #expect(flight.isFlying)
        clock.move(by: 0.2)
        await settle(until: { !flight.isFlying }, for: 20)
        #expect(!flight.isFlying && flight.progress == 0)
    }
}
