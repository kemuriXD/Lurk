import SwiftUI

/// The preview that grows out of its card into the player, and shrinks back into it when the stream is left.
///
/// It goes by the clock and not by a system animation, so a press on the way turns it round from where it is. Without
/// a card to start from or to end in, and with less motion, the player fades where it is.
@MainActor
@Observable
final class PreviewFlight {
    /// How everything stands at one moment.
    struct Look: Equatable {
        fileprivate let card: CGRect?
        /// From the card, at 0, to the player, at 1.
        fileprivate let way: Double
        /// How much of the preview is there.
        let preview: Double

        /// How much of the lists is there.
        var list: Double { 1 - way * preview }
        /// How much there is of what lies on the video and beside it. It comes when the preview has nearly arrived.
        var page: Double { max(0, (way - 0.6) / 0.4) * preview }

        /// Where the preview is, on its way to or from `video`.
        func frame(over video: CGRect) -> CGRect {
            guard let card, way < 1 else { return video }
            func between(_ side: (CGRect) -> CGFloat) -> CGFloat { side(card) + (side(video) - side(card)) * way }
            return CGRect(
                x: between(\.minX), y: between(\.minY), width: between(\.width), height: between(\.height)
            )
        }

        /// The card's corners straighten on the way.
        func corner(of card: CGFloat) -> CGFloat { card * (1 - way) }
    }

    private static let length = 0.32
    private static let fade = 0.15

    private(set) var isFlying = false
    /// Whether a stream is open, or on its way to be.
    private(set) var isOpen = false
    private(set) var picture: URL?
    private(set) var channel: String?
    /// The card it goes to or comes from.
    private(set) var card: CGRect?
    /// Whose last picture is shown on the way back.
    @ObservationIgnored var player: LurkPlayer?

    private var way = Leg(at: 0)
    private var presence = Leg(at: 1)
    @ObservationIgnored private var landing: Task<Void, Never>?
    @ObservationIgnored private let pace: Double
    @ObservationIgnored private let lessMotion: () -> Bool

    /// `pace` makes it slower for a test that looks at it on the way. At 0 it is there at once.
    init(
        pace: Double = 1, lessMotion: @escaping () -> Bool = { UIAccessibility.isReduceMotionEnabled }
    ) {
        self.pace = pace
        self.lessMotion = lessMotion
    }

    /// 0 for the lists, 1 for the player.
    var progress: Double { 1 - look(at: .now).list }

    func look(at time: Date) -> Look {
        Look(card: card, way: way.value(at: time), preview: presence.value(at: time))
    }

    /// Grows out of `card`. A press while a stream is open already does nothing.
    func open(from card: CGRect?, picture: URL?, channel: String? = nil, at time: Date = .now) {
        guard !isOpen else { return }
        isOpen = true
        let turnsRound = isFlying && channel != nil && channel == self.channel
        self.picture = picture
        self.channel = channel
        if turnsRound {
            way = leg(from: way.value(at: time), to: 1, at: time, in: Self.length)
            presence = leg(from: presence.value(at: time), to: 1, at: time, in: Self.fade)
        } else if let card, !lessMotion() {
            self.card = card
            way = leg(from: 0, to: 1, at: time, in: Self.length)
            presence = Leg(at: 1)
        } else {
            self.card = nil
            way = Leg(at: 1)
            presence = leg(from: 0, to: 1, at: time, in: Self.fade)
        }
        takeOff(at: time)
    }

    /// Shrinks into `card`, from wherever it is. nil: the card has gone.
    func close(to card: CGRect?, at time: Date = .now) {
        guard isOpen else { return }
        isOpen = false
        if let card, !lessMotion() {
            self.card = card
            way = leg(from: way.value(at: time), to: 0, at: time, in: Self.length)
        } else {
            fadeAway(at: time)
        }
        takeOff(at: time)
    }

    /// Another channel is on: what goes back is its preview.
    func shows(_ picture: URL?, of channel: String) {
        guard isOpen, channel != self.channel else { return }
        self.picture = picture
        self.channel = channel
    }

    /// The card isn't where the preview was to go any more.
    func lostCard(at time: Date = .now) {
        guard isFlying, !isOpen, presence.end == 1 else { return }
        fadeAway(at: time)
        takeOff(at: time)
    }

    /// At once back to the lists, without any of it.
    func forget() {
        isOpen = false
        end()
    }

    private func fadeAway(at time: Date) {
        way = Leg(at: way.value(at: time))
        presence = leg(from: presence.value(at: time), to: 0, at: time, in: Self.fade)
    }

    private func leg(from start: Double, to end: Double, at time: Date, in length: Double) -> Leg {
        Leg(start: start, end: end, startedAt: time, length: length * pace * abs(end - start))
    }

    private func takeOff(at time: Date) {
        landing?.cancel()
        let end = max(way.endsAt, presence.endsAt)
        guard pace > 0, end > time else { return self.end() }
        isFlying = true
        landing = Task { [weak self] in
            try? await Task.sleep(for: .seconds(end.timeIntervalSince(time)))
            if !Task.isCancelled { self?.end() }
        }
    }

    private func end() {
        landing?.cancel()
        landing = nil
        isFlying = false
        way = Leg(at: isOpen ? 1 : 0)
        presence = Leg(at: 1)
        if !isOpen {
            card = nil
            picture = nil
            channel = nil
        }
    }
}

/// From one value to another in a given time, slowly at both ends.
private struct Leg: Equatable {
    let start: Double
    let end: Double
    var startedAt = Date.distantPast
    var length = 0.0

    init(at value: Double) {
        start = value
        end = value
    }

    init(start: Double, end: Double, startedAt: Date, length: Double) {
        self.start = start
        self.end = end
        self.startedAt = startedAt
        self.length = length
    }

    var endsAt: Date { startedAt + length }

    func value(at time: Date) -> Double {
        let gone = time.timeIntervalSince(startedAt)
        // Dates are not exact to the last digit.
        guard length - gone > 0.0001 else { return end }
        let part = max(0, gone / length)
        return start + (end - start) * part * part * (3 - 2 * part)
    }
}
