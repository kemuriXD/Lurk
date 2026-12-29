import SwiftUI

/// How a button or a row gives way under a finger. The press itself never waits for it.
struct PressStyle: ButtonStyle {
    enum Kind {
        case button, row

        var size: CGFloat { self == .button ? 0.94 : 0.97 }
    }

    let kind: Kind

    func makeBody(configuration: Configuration) -> some View {
        Pressed(configuration: configuration, kind: kind)
    }

    private struct Pressed: View {
        let configuration: Configuration
        let kind: Kind
        @Environment(\.accessibilityReduceMotion) private var reduceMotion

        var body: some View {
            configuration.label
                .modifier(PressLook(isPressed: configuration.isPressed, kind: kind, lessMotion: reduceMotion))
        }
    }
}

struct PressLook: ViewModifier {
    let isPressed: Bool
    let kind: PressStyle.Kind
    let lessMotion: Bool
    @State private var isDown = false
    @State private var isHeld = false
    /// All the way down, so that it may come back.
    @State private var hasArrived = false

    private static let down = Animation.easeOut(duration: 0.08)
    private static let back = Animation.easeOut(duration: 0.2)

    func body(content: Content) -> some View {
        content
            .scaleEffect(isDown && !lessMotion ? kind.size : 1)
            .opacity(isDown ? (lessMotion ? 0.6 : 0.8) : 1)
            .onChange(of: isPressed) { _, isPressed in
                isHeld = isPressed
                if isPressed { press() } else if hasArrived { release() }
            }
    }

    private func press() {
        hasArrived = false
        withAnimation(Self.down) {
            isDown = true
        } completion: {
            hasArrived = true
            // A quick tap has let go by now. It is seen as well, because it goes all the way down first.
            if !isHeld { release() }
        }
    }

    private func release() {
        withAnimation(Self.back) { isDown = false }
    }
}
