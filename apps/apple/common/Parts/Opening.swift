import SwiftUI

/// On an empty screen the logo builds itself and looks at the viewer, and its pupil opens into the app, which is
/// already loading underneath.
struct Opening: View {
    /// How far the logo stands above the middle of the screen, in points.
    #if os(tvOS)
        static let raise: CGFloat = 0
    #else
        static let raise: CGFloat = 32
    #endif

    let ended: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        OpeningPlay(isStill: reduceMotion, ended: ended)
    }
}

/// The opening from its first frame to its end. A still one is the finished logo, which stands there for a moment.
struct OpeningPlay: View {
    static let stillLength = 0.5

    let isStill: Bool
    var frames = ScreenFrames()
    let ended: () -> Void
    @State private var time = OpeningTime()
    @State private var stop: () -> Void = {}

    var body: some View {
        OpeningFrame(pose: isStill ? OpeningPose() : OpeningPose(at: time.seconds))
            .accessibilityElement()
            .accessibilityLabel("Lurk")
            .onAppear(perform: play)
            .onDisappear { stop() }
    }

    private func play() {
        let length = isStill ? Self.stillLength : OpeningPose.length
        stop = frames.each { [time] now in
            time.frame(at: now)
            guard time.seconds >= length else { return }
            stop()
            ended()
        }
    }
}

/// One moment of the opening, over whatever is under it.
struct OpeningFrame: View {
    let pose: OpeningPose

    var body: some View {
        Canvas { context, size in
            OpeningDrawing(pose: pose, raise: Opening.raise).draw(in: context, size: size)
        }
        .ignoresSafeArea()
    }
}

/// How long the opening has been going. It starts with the first frame that is on time: the first ones of a cold start
/// take long, and a movement that began with them would be half over by the time it is seen.
@MainActor
@Observable
final class OpeningTime {
    /// A frame that comes later than this after the one before it is a late one.
    private static let late = 0.05
    /// Nobody waits longer than this many frames for one that is on time.
    private static let mostFrames = 5

    private(set) var seconds = 0.0
    @ObservationIgnored private var start: Double?
    @ObservationIgnored private var last: Double?
    @ObservationIgnored private var waited = 0

    func frame(at now: Double) {
        if let start {
            seconds = now - start
            return
        }
        waited += 1
        if let last, now - last <= Self.late || waited == Self.mostFrames { start = now }
        last = now
    }
}

/// The frames of the screen, each with its time in seconds.
struct ScreenFrames {
    /// Calls back with every frame, until what it gives back is called.
    var each: @MainActor (_ frame: @escaping @MainActor (Double) -> Void) -> () -> Void = { frame in
        let link = CADisplayLink(target: FrameTarget(frame), selector: #selector(FrameTarget.tick))
        link.add(to: .main, forMode: .common)
        return { link.invalidate() }
    }
}

private final class FrameTarget: NSObject {
    private let frame: @MainActor (Double) -> Void

    init(_ frame: @escaping @MainActor (Double) -> Void) { self.frame = frame }

    @MainActor @objc func tick(_ link: CADisplayLink) { frame(link.timestamp) }
}
