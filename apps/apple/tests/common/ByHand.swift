import Foundation
import Observation
import SwiftUI
import os

@testable import LurkApple

/// A clock that only goes on when a test says so. However slowly the machine draws, what goes by it waits.
@MainActor
@Observable
final class HandClock: FlightClock {
    private static let start = Date(timeIntervalSince1970: 1_800_000_000)

    private(set) var now = start
    @ObservationIgnored private let instant = ContinuousClock.now

    /// The same for what doesn't go by dates.
    var instantNow: ContinuousClock.Instant { instant + .seconds(now.timeIntervalSince(Self.start)) }

    func move(by seconds: Double) { now += seconds }

    func time(at _: Date) -> Date { now }

    func sleep(from _: Date, until end: Date) async {
        while now < end, !Task.isCancelled { try? await Task.sleep(for: .milliseconds(5)) }
    }
}

/// How far a movement of SwiftUI is, from 0 to 1. It stands there until a test moves it on.
final class HandMovement: Sendable {
    private let state: OSAllocatedUnfairLock<Double>

    init(at progress: Double = 0) { state = OSAllocatedUnfairLock(initialState: progress) }

    var progress: Double {
        get { state.withLock { $0 } }
        set { state.withLock { $0 = newValue } }
    }

    var animation: Animation { Animation(Course(movement: self)) }

    private struct Course: CustomAnimation {
        let movement: HandMovement

        func animate<V: VectorArithmetic>(value: V, time _: TimeInterval, context _: inout AnimationContext<V>) -> V? {
            let progress = movement.progress
            return progress < 1 ? value.scaled(by: progress) : nil
        }

        static func == (one: Course, other: Course) -> Bool { one.movement === other.movement }

        func hash(into hasher: inout Hasher) { hasher.combine(ObjectIdentifier(movement)) }
    }
}
