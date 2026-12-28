import SwiftUI

/// How the logo stands at one moment of the opening. As it is made, it is the finished logo at rest.
struct OpeningPose: Equatable {
    /// The size of the whole logo.
    var zoom = 1.0
    /// How much of the wall is up, and how much of the foot is rolled out.
    var top = 1.0
    var foot = 1.0
    /// 0 while the face is behind the wall, 1 once it is out.
    var face = 1.0
    /// Where the pupil is on its way from the middle of the eye.
    var lookX = 0.54
    var lookY = 0.43
    /// How far the eye is open.
    var lid = 1.0
    /// 0 while the pupil is a pupil, 1 once it is so wide that it fills the screen.
    var hole = 0.0
    /// How much of the app shows through the pupil. At 0 the pupil is solid.
    var app = 0.0
    /// How far the logo around the pupil has gone dark.
    var dim = 0.0
}

extension OpeningPose {
    /// How long the opening takes, up to the moment nothing of it is left.
    static let length = 1.45

    /// The pose `seconds` after the start.
    init(at seconds: Double) {
        zoom = Self.zooming.value(at: seconds)
        top = Self.wall.value(at: seconds)
        foot = Self.rolling.value(at: seconds)
        face = Self.peeking.value(at: seconds)
        lookX = Self.lookingAcross.value(at: seconds)
        lookY = Self.lookingDown.value(at: seconds)
        lid = Self.blinking.value(at: seconds)
        hole = Self.widening.value(at: seconds)
        app = Self.showing.value(at: seconds)
        dim = Self.darkening.value(at: seconds)
    }

    // The curves of the drawing. Two of them go a little past their end and come back.
    private static let soft = curve(0.3, 1.25, 0.5, 1)
    private static let pop = curve(0.34, 1.56, 0.64, 1)
    private static let turn = curve(0.6, 0, 0.25, 1)
    private static let open = curve(0.6, 0, 0.7, 0.6)

    private static func curve(_ x1: Double, _ y1: Double, _ x2: Double, _ y2: Double) -> UnitCurve {
        .bezier(startControlPoint: UnitPoint(x: x1, y: y1), endControlPoint: UnitPoint(x: x2, y: y2))
    }

    private static let zooming = Track([Step(0, 0), Step(0.13, 1, soft)])
    private static let wall = Track([Step(0.09, 0), Step(0.37, 1, soft)])
    private static let rolling = Track([Step(0.25, 0), Step(0.53, 1, soft)])
    private static let peeking = Track([Step(0.53, 0), Step(0.79, 1, pop)])
    private static let lookingAcross = Track([Step(0.77, 1), Step(0.93, 0, turn)])
    private static let lookingDown = Track([Step(0.77, 0.43), Step(0.93, 0, turn)])
    private static let blinking = Track([Step(0.8, 1), Step(0.845, 0.1), Step(0.875, 0.1), Step(0.93, 1)])
    private static let widening = Track([Step(0.96, 0), Step(length, 1, open)])
    private static let darkening = Track([Step(1.09, 0), Step(dark, 1)])
    private static let showing = Track([Step(dark, 0), Step(1.365, 1)])

    /// When nothing of the logo is left to see. The app doesn't show before that.
    private static let dark = 1.245
}

/// A value that is reached at a time, along a curve from the step before.
private struct Step {
    let time: Double
    let value: Double
    let curve: UnitCurve

    init(_ time: Double, _ value: Double, _ curve: UnitCurve = .linear) {
        self.time = time
        self.value = value
        self.curve = curve
    }
}

private struct Track {
    let steps: [Step]

    init(_ steps: [Step]) { self.steps = steps }

    func value(at time: Double) -> Double {
        // Before the first step and after the last one it stands still.
        guard let next = steps.firstIndex(where: { time < $0.time }) else { return steps[steps.count - 1].value }
        guard next > 0 else { return steps[0].value }
        let from = steps[next - 1]
        let to = steps[next]
        let way = to.curve.value(at: (time - from.time) / (to.time - from.time))
        return from.value + (to.value - from.value) * way
    }
}
