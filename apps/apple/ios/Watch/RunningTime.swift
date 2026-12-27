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
        Text(Lurk.feature.common.formatRunningTime(startedAtMillis: millis(startedAt), nowMillis: millis(date)))
            .textStyle(style)
            .accessibilityValue(isLive ? "Live" : "Behind live")
            .accessibilityAddTraits(.updatesFrequently)
    }

    private func millis(_ date: Date) -> Int64 {
        Int64((date.timeIntervalSince1970 * 1000).rounded())
    }
}
