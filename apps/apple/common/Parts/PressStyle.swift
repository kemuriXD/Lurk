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
    @State private var wentDownAt = ContinuousClock.now

    private static let down = 0.08
    private static let back = 0.2

    func body(content: Content) -> some View {
        content
            .scaleEffect(isDown && !lessMotion ? kind.size : 1)
            .animation(.easeOut(duration: isDown ? Self.down : Self.back), value: isDown)
            .opacity(isPressed ? (lessMotion ? 0.6 : 0.8) : 1)
            .task(id: isPressed) {
                if isPressed {
                    wentDownAt = .now
                    isDown = true
                } else {
                    // A quick tap is seen as well: it goes all the way down first.
                    try? await Task.sleep(until: wentDownAt + .seconds(Self.down))
                    if !Task.isCancelled { isDown = false }
                }
            }
    }
}
