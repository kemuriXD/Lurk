import LurkShared
import SwiftUI

/// How long the stream has been on. It counts by itself, so that a second passing draws nothing else again.
struct RunningTime: View {
    let startedAt: Date
    let style: TextToken
    let isLive: Bool
    @Environment(\.holdsStill) private var holdsStill

    /// The moment it shows on a page that holds still.
    static let stillAt = Date(timeIntervalSince1970: 1_800_000_000)

    var body: some View {
        Group {
            if holdsStill {
                text(at: Self.stillAt)
            } else {
                TimelineView(.periodic(from: startedAt, by: 1)) { text(at: $0.date) }
            }
        }
        .monospacedDigit()
        .fixedSize()
    }

    private func text(at date: Date) -> some View {
        Text(Lurk.feature.common.formatRunningTime(startedAtMillis: startedAt.millis, nowMillis: date.millis))
            .textStyle(style)
            .accessibilityValue(isLive ? "Live" : "Behind live")
            .accessibilityAddTraits(.updatesFrequently)
    }
}

/// The same in hours and minutes, for a list whose cards share one clock.
struct ShortRunningTime: View {
    let startedAt: Date
    let now: Date
    let style: TextToken

    var body: some View {
        Text(Lurk.feature.common.formatRunningTimeShort(startedAtMillis: startedAt.millis, nowMillis: now.millis))
            .textStyle(style)
            .monospacedDigit()
    }
}

extension Date {
    fileprivate var millis: Int64 { Int64((timeIntervalSince1970 * 1000).rounded()) }
}
