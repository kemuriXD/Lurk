import SwiftUI

/// The time the opening goes by.
struct OpeningClock {
    var now: () -> ContinuousClock.Instant = { .now }
    var sleep: (ContinuousClock.Instant) async -> Void = { try? await Task.sleep(until: $0, clock: .continuous) }
}

/// The face peeks out from behind the wall and blinks, over the list that is already loading. It starts where the
/// system's own opening picture left the logo.
struct Opening: View {
    static let length = Duration.milliseconds(970)
    /// How far the logo stands above the middle of the screen.
    #if os(tvOS)
        static let lift: CGFloat = 0
    #else
        static let lift: CGFloat = -35.5
    #endif

    private static let fading = 0.12

    var clock = OpeningClock()
    let ended: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var out: CGFloat = 0
    @State private var eyelid: CGFloat = 1
    @State private var isGoing = false

    var body: some View {
        OpeningFrame(out: reduceMotion ? 1 : out, eyelid: eyelid)
            .opacity(isGoing ? 0 : 1)
            .accessibilityElement()
            .accessibilityLabel("Lurk")
            .task { await play() }
    }

    private func play() async {
        let started = clock.now()
        if !reduceMotion {
            withAnimation(.timingCurve(0.34, 1.56, 0.64, 1, duration: 0.3).delay(0.2)) { out = 1 }
            withAnimation(.linear(duration: 0.035).delay(0.6)) { eyelid = 0.15 }
            withAnimation(.linear(duration: 0.035).delay(0.635)) { eyelid = 1 }
        }
        await clock.sleep(started + Self.length - .seconds(Self.fading))
        withAnimation(.easeOut(duration: Self.fading)) { isGoing = true }
        await clock.sleep(started + Self.length)
        ended()
    }
}

/// One moment of the opening.
struct OpeningFrame: View {
    let out: CGFloat
    var eyelid: CGFloat = 1
    @Environment(\.colors) private var colors

    var body: some View {
        ZStack {
            colors.background
            Logo(out: out, eyelid: eyelid)
                .scaleEffect(Geist.pointsPerUnit)
                .offset(y: Opening.lift)
        }
        .ignoresSafeArea()
    }
}
