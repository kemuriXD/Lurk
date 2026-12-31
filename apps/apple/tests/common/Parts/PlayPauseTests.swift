import SwiftUI
import Testing

@testable import LurkApple

/// The same outline as on Android, by the same numbers: ten points here to each of the 44 parts it is drawn in.
struct PlayPauseTests {
    private static let side = 440
    private let start = Date(timeIntervalSince1970: 1_800_000_000)

    @Test func isTwoBarsWhilePlaying() throws {
        let bars = outline(at: 0)
        let row = runs { bars.contains(point($0, Self.side / 2)) }
        try #require(row.count == 2)
        expectNear(row[0], 130...195)
        expectNear(row[1], 244...309)
        for column in [160, 280] {
            let ink = runs { bars.contains(point(column, $0)) }
            try #require(ink.count == 1)
            expectNear(ink[0], 110...329)
        }
        #expect(!bars.contains(point(131, 111)))
        #expect(!bars.contains(point(308, 328)))
    }

    @Test func isATriangleWhilePaused() throws {
        let triangle = outline(at: 1)
        let row = runs { triangle.contains(point($0, Self.side / 2)) }
        try #require(row.count == 1)
        expectNear(row[0], 147...325)
        let back = runs { triangle.contains(point(152, $0)) }
        try #require(back.count == 1)
        expectNear(back[0], 110...329)
        // In one piece, and narrower with every step to the right.
        let heights = (152...320).map { column in runs { triangle.contains(point(column, $0)) }.map(\.count) }
        #expect(heights.allSatisfy { $0.count == 1 })
        #expect(zip(heights, heights.dropFirst()).allSatisfy { $1[0] <= $0[0] })
        #expect(!triangle.contains(point(148, 111)))
    }

    @Test func halfwayIsBothHalvesOnTheirWay() throws {
        let half = outline(at: 0.5)
        let row = runs { half.contains(point($0, Self.side / 2)) }
        try #require(row.count == 2)
        // The gap has nearly closed, and the right half has begun to point.
        #expect((10...25).contains(row[1].lowerBound - row[0].upperBound))
        let left = runs { half.contains(point(160, $0)) }
        let right = runs { half.contains(point(300, $0)) }
        #expect((200...220).contains(left[0].count))
        #expect((100...190).contains(right[0].count))
    }

    @Test func turnsIn200Milliseconds() {
        var turn = PlayPauseTurn(playing: true)
        #expect(turn.progress(at: start) == 0)
        turn.turn(toPlaying: false, at: start, moves: true)
        #expect(near(turn.progress(at: start + 0.1), 0.5))
        #expect(turn.progress(at: start + 0.2) == 1)
        #expect(near(turn.timeLeft(at: start + 0.05), 0.15))
    }

    @Test func aPressHalfwayTurnsItRound() {
        var turn = PlayPauseTurn(playing: true)
        turn.turn(toPlaying: false, at: start, moves: true)
        turn.turn(toPlaying: true, at: start + 0.1, moves: true)
        #expect(near(turn.progress(at: start + 0.1), 0.5))
        #expect(near(turn.progress(at: start + 0.15), 0.25))
        #expect(turn.progress(at: start + 0.2) == 0)
    }

    @Test func swapsAtOnceWithLessMotion() {
        var turn = PlayPauseTurn(playing: true)
        turn.turn(toPlaying: false, at: start, moves: false)
        #expect(turn.progress(at: start) == 1)
        #expect(turn.timeLeft(at: start) == 0)
    }

    private func outline(at progress: Double) -> CGPath {
        PlayPauseShape(progress: progress)
            .path(in: CGRect(x: 0, y: 0, width: Self.side, height: Self.side)).cgPath
    }

    private func point(_ column: Int, _ row: Int) -> CGPoint { CGPoint(x: Double(column) + 0.5, y: Double(row) + 0.5) }

    /// The stretches of ink along one line.
    private func runs(_ isInk: (Int) -> Bool) -> [ClosedRange<Int>] {
        var found: [ClosedRange<Int>] = []
        for place in 0..<Self.side where isInk(place) {
            if let last = found.last, last.upperBound == place - 1 {
                found[found.count - 1] = last.lowerBound...place
            } else {
                found.append(place...place)
            }
        }
        return found
    }

    private func near(_ one: Double, _ other: Double) -> Bool { abs(one - other) < 0.001 }

    private func expectNear(
        _ actual: ClosedRange<Int>, _ expected: ClosedRange<Int>, _ location: SourceLocation = #_sourceLocation
    ) {
        #expect(abs(actual.lowerBound - expected.lowerBound) <= 2, "\(actual)", sourceLocation: location)
        #expect(abs(actual.upperBound - expected.upperBound) <= 2, "\(actual)", sourceLocation: location)
    }
}
