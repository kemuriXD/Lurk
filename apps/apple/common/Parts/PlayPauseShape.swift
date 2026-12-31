import SwiftUI

/// Pause while `playing`, play otherwise. The two bars turn into the two halves of the triangle and back; a press on
/// the way turns them round where they are. It says nothing to VoiceOver.
struct PlayPauseIcon: View {
    let playing: Bool
    let size: CGFloat
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var turn: PlayPauseTurn
    @State private var isTurning = false

    init(playing: Bool, size: CGFloat) {
        self.playing = playing
        self.size = size
        _turn = State(initialValue: PlayPauseTurn(playing: playing))
    }

    var body: some View {
        TimelineView(.animation(paused: !isTurning)) { time in
            PlayPauseShape(progress: isTurning ? turn.progress(at: time.date) : turn.target)
        }
        .frame(width: size, height: size)
        // A finger may land between the bars.
        .contentShape(Rectangle())
        .accessibilityHidden(true)
        .onChange(of: playing) { _, playing in
            turn.turn(toPlaying: playing, at: .now, moves: !reduceMotion)
            isTurning = turn.timeLeft(at: .now) > 0
        }
        .task(id: turn) {
            try? await Task.sleep(for: .seconds(turn.timeLeft(at: .now)))
            if !Task.isCancelled { isTurning = false }
        }
    }
}

/// Where the icon is between pause, at 0, and play, at 1, and where it goes.
struct PlayPauseTurn: Equatable {
    private static let length = 0.2

    private(set) var target: Double
    private var start: Double
    private var startedAt = Date.distantPast

    init(playing: Bool) {
        target = playing ? 0 : 1
        start = target
    }

    /// Goes there from where it is now, at the same pace. Without `moves` it is there at once.
    mutating func turn(toPlaying playing: Bool, at time: Date, moves: Bool) {
        let now = progress(at: time)
        target = playing ? 0 : 1
        start = moves ? now : target
        startedAt = time
    }

    func progress(at time: Date) -> Double {
        let gone = max(0, time.timeIntervalSince(startedAt)) / Self.length
        return target > start ? min(target, start + gone) : max(target, start - gone)
    }

    func timeLeft(at time: Date) -> Double { abs(target - progress(at: time)) * Self.length }
}

/// The outline at `progress` from pause, at 0, to play, at 1. The numbers are the same as on Android.
struct PlayPauseShape: Shape {
    let progress: Double

    /// It is drawn in this many parts each way.
    private static let parts = 44.0
    private static let round = 0.8

    private static let leftBar = Half(left: 13, leftReach: 11, right: 19.6, rightReach: 11)
    private static let rightBar = Half(left: 24.4, leftReach: 11, right: 31, rightReach: 11)
    // The halves of the triangle lie a little over each other, so that no line is seen between them.
    private static let back = Half(left: 14.7, leftReach: 11.47, right: 24.6, rightReach: 5.49)
    private static let tip = Half(left: 23.3, leftReach: 6.28, right: 32.5, rightReach: 0.72)

    func path(in rect: CGRect) -> Path {
        let inner = Self.round * (1 - progress)
        var path = Path()
        Self.leftBar.towards(Self.back, progress).add(to: &path, leftRound: Self.round, rightRound: inner)
        Self.rightBar.towards(Self.tip, progress).add(to: &path, leftRound: inner, rightRound: Self.round)
        let scale = min(rect.width, rect.height) / Self.parts
        return path.applying(CGAffineTransform(translationX: rect.minX, y: rect.minY).scaledBy(x: scale, y: scale))
    }

    /// One half of the icon: where its sides are, and how far each reaches up and down from the middle.
    private struct Half {
        let left: Double
        let leftReach: Double
        let right: Double
        let rightReach: Double

        func towards(_ other: Half, _ progress: Double) -> Half {
            func between(_ one: Double, _ two: Double) -> Double { one + (two - one) * progress }
            return Half(
                left: between(left, other.left), leftReach: between(leftReach, other.leftReach),
                right: between(right, other.right), rightReach: between(rightReach, other.rightReach)
            )
        }

        func add(to path: inout Path, leftRound: Double, rightRound: Double) {
            let middle = PlayPauseShape.parts / 2
            let corners = [
                (CGPoint(x: left, y: middle - leftReach), leftRound),
                (CGPoint(x: right, y: middle - rightReach), rightRound),
                (CGPoint(x: right, y: middle + rightReach), rightRound),
                (CGPoint(x: left, y: middle + leftReach), leftRound),
            ]
            for (index, (corner, round)) in corners.enumerated() {
                let before = corners[(index + corners.count - 1) % corners.count].0
                let after = corners[(index + 1) % corners.count].0
                let from = corner.cut(towards: before, from: after, round: round)
                if index == 0 { path.move(to: from) } else { path.addLine(to: from) }
                path.addQuadCurve(to: corner.cut(towards: after, from: before, round: round), control: corner)
            }
            path.closeSubpath()
        }
    }
}

extension CGPoint {
    /// Where the rounding of this corner ends on the way to `next`: the sharper it is the further, but halfway at most.
    fileprivate func cut(towards next: CGPoint, from other: CGPoint, round: Double) -> CGPoint {
        let length = hypot(next.x - x, next.y - y)
        let otherLength = hypot(other.x - x, other.y - y)
        let along = CGVector(dx: (next.x - x) / length, dy: (next.y - y) / length)
        let cos = (along.dx * (other.x - x) + along.dy * (other.y - y)) / otherLength
        let way = min(round * ((1 + cos) / (1 - cos)).squareRoot(), length / 2)
        return CGPoint(x: x + along.dx * way, y: y + along.dy * way)
    }
}
