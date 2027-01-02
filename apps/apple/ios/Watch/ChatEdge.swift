import SwiftUI

/// A width on its way while a finger has the edge of chat.
struct HeldWidth: Equatable {
    private let start: CGFloat
    private let limits: ClosedRange<CGFloat>
    private(set) var width: CGFloat

    init(_ width: CGFloat, limits: ClosedRange<CGFloat>) {
        start = width
        self.limits = limits
        self.width = width
    }

    /// The finger is this far to the right of where it took the edge. Says whether chat has come to a limit with that.
    mutating func move(_ way: CGFloat) -> Bool {
        let before = width
        width = (start - way).clamped(to: limits)
        return width != before && (width == limits.lowerBound || width == limits.upperBound)
    }
}

/// The edge of chat beside or over a video. Held for a moment, it can be dragged.
struct ChatEdge: View {
    let column: ChatColumn
    let screen: CGSize
    /// Told every width on the way.
    let moved: (CGFloat) -> Void
    /// The finger has let go.
    let chosen: (CGFloat) -> Void
    @State private var held: HeldWidth?
    /// Each time the finger is to feel something.
    @State private var touches = 0

    /// How far from the edge a finger may be: more over the picture, where nothing else is that near.
    private static let outside: CGFloat = 16
    private static let inside: CGFloat = 12
    private static let step: CGFloat = 24

    var body: some View {
        ZStack {
            marks.allowsHitTesting(false)
            HoldAndDrag(moved: follow, ended: letGo)
                .frame(width: Self.outside + Self.inside)
                .offset(x: (Self.inside - Self.outside) / 2)
                .accessibilityElement()
                .accessibilityLabel("Width of chat")
                .accessibilityValue("\(Int((column.width / screen.width * 100).rounded())) percent")
                .accessibilityAdjustableAction(step)
                .reads(.chatWidth)
        }
        .frame(width: 2 * Self.outside, height: screen.height)
        .sensoryFeedback(.impact, trigger: touches)
    }

    private var marks: some View {
        ZStack {
            if held != nil {
                Rectangle().fill(Tokens.dark.accent).frame(width: 3)
                Capsule().fill(Tokens.dark.accent).frame(width: 8, height: 64)
            } else if !column.isOver {
                Capsule().fill(Tokens.dark.textQuiet.opacity(0.7)).frame(width: 4, height: 40)
            }
        }
    }

    private func follow(_ way: CGFloat) {
        if held == nil {
            held = HeldWidth(column.width, limits: ChatColumn.limits(on: screen))
            touches += 1
        }
        guard var next = held else { return }
        if next.move(way) { touches += 1 }
        held = next
        if next.width != column.width { moved(next.width) }
    }

    /// Also when the system takes the finger away.
    private func letGo() {
        guard let held else { return }
        self.held = nil
        chosen(held.width)
    }

    private func step(_ way: AccessibilityAdjustmentDirection) {
        let limits = ChatColumn.limits(on: screen)
        switch way {
        case .increment: chosen((column.width + Self.step).clamped(to: limits))
        case .decrement: chosen((column.width - Self.step).clamped(to: limits))
        @unknown default: break
        }
    }
}

/// A finger that rests for a moment and then moves. It counts from where the finger came down, which a drag that
/// follows a long press in SwiftUI does not.
private struct HoldAndDrag: UIViewRepresentable {
    /// Told how far to the right the finger is, first of all when it has rested long enough.
    let moved: (CGFloat) -> Void
    let ended: () -> Void

    func makeUIView(context: Context) -> Grip { Grip() }

    func updateUIView(_ grip: Grip, context: Context) {
        grip.moved = moved
        grip.ended = ended
    }

    final class Grip: UIView {
        var moved: (CGFloat) -> Void = { _ in }
        var ended: () -> Void = {}
        private var start: CGFloat = 0

        init() {
            super.init(frame: .zero)
            let hold = UILongPressGestureRecognizer(target: self, action: #selector(held))
            hold.minimumPressDuration = 0.3
            addGestureRecognizer(hold)
        }

        @available(*, unavailable) required init?(coder: NSCoder) { nil }

        @objc private func held(_ hold: UILongPressGestureRecognizer) {
            // In the window, because the edge moves with the finger.
            let place = hold.location(in: window).x
            switch hold.state {
            case .began:
                start = place
                moved(0)
            case .changed: moved(place - start)
            case .ended, .cancelled, .failed: ended()
            default: break
            }
        }
    }
}
