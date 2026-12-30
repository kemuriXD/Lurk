import SwiftUI

/// How a button or a row gives way under a finger. The press itself never waits for it.
struct PressStyle: PrimitiveButtonStyle {
    enum Kind {
        case button, row

        var size: CGFloat { self == .button ? 0.94 : 0.97 }
    }

    let kind: Kind

    func makeBody(configuration: Configuration) -> some View {
        Counted(configuration: configuration, kind: kind)
    }

    /// A tap can be over before the system has said that a finger is down.
    private struct Counted: View {
        let configuration: Configuration
        let kind: Kind
        @State private var taps = 0

        var body: some View {
            Button(role: configuration.role) {
                taps += 1
                configuration.trigger()
            } label: {
                configuration.label
            }
            .buttonStyle(Held(kind: kind, taps: taps))
        }
    }

    private struct Held: ButtonStyle {
        let kind: Kind
        let taps: Int

        func makeBody(configuration: Configuration) -> some View {
            Pressed(configuration: configuration, kind: kind, taps: taps)
        }
    }

    private struct Pressed: View {
        let configuration: ButtonStyleConfiguration
        let kind: Kind
        let taps: Int
        @Environment(\.accessibilityReduceMotion) private var reduceMotion

        var body: some View {
            configuration.label
                .modifier(
                    PressLook(isPressed: configuration.isPressed, taps: taps, kind: kind, lessMotion: reduceMotion))
        }
    }
}

struct PressLook: ViewModifier {
    let isPressed: Bool
    /// How often it has been pressed.
    let taps: Int
    let kind: PressStyle.Kind
    let lessMotion: Bool
    var down = Animation.easeOut(duration: 0.08)
    var back = Animation.easeOut(duration: 0.2)
    @State private var isDown = false
    @State private var isHeld = false
    /// When the last finger that was seen has let go. Its tap comes with that, or not at all.
    @State private var letGoAt: ContinuousClock.Instant?
    /// All the way down, so that it may come back.
    @State private var hasArrived = false

    func body(content: Content) -> some View {
        content
            .scaleEffect(isDown && !lessMotion ? kind.size : 1)
            .opacity(isDown ? (lessMotion ? 0.6 : 0.8) : 1)
            .onChange(of: isPressed) { _, isPressed in
                isHeld = isPressed
                if !isPressed { letGoAt = .now }
                if isPressed { press() } else if hasArrived { release() }
            }
            .onChange(of: taps) {
                let isSeen = isHeld || letGoAt.map { $0.duration(to: .now) < .milliseconds(100) } ?? false
                if !isSeen { press() }
            }
    }

    private func press() {
        hasArrived = false
        withAnimation(down) {
            isDown = true
        } completion: {
            hasArrived = true
            // A quick tap has let go by now. It is seen as well, because it goes all the way down first.
            if !isHeld { release() }
        }
    }

    private func release() {
        withAnimation(back) { isDown = false }
    }
}
