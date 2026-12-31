import SwiftUI

/// How the controls come and go.
enum ControlsFade {
    static func time(showing: Bool) -> Double { showing ? 0.15 : 0.25 }

    static func animation(showing: Bool) -> Animation { .easeOut(duration: time(showing: showing)) }
}
