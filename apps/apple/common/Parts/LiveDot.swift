import SwiftUI
import UIKit

/// The red dot beside what is live, with a soft ring that grows and fades. The ring is a layer animation, so the app
/// draws nothing while it runs.
struct LiveDot: View {
    let moving: Bool
    var side = LiveDotView.side
    @Environment(\.colors) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.holdsStill) private var holdsStill

    var body: some View {
        DotLayers(colour: colors.live, side: side, moving: moving && !reduceMotion && !holdsStill)
            .frame(width: side, height: side)
            .accessibilityHidden(true)
    }
}

private struct DotLayers: UIViewRepresentable {
    let colour: Color
    let side: CGFloat
    let moving: Bool

    func makeUIView(context _: Context) -> LiveDotView {
        LiveDotView(frame: CGRect(x: 0, y: 0, width: side, height: side))
    }

    func updateUIView(_ view: LiveDotView, context _: Context) {
        view.colour = UIColor(colour)
        view.isMoving = moving
    }
}

/// The dot itself, as wide as the frame it is made with. At rest the ring stands wide and faint, as it is drawn.
final class LiveDotView: UIView {
    /// How wide it is in a list.
    static let side: CGFloat = 7
    private static let pulse = "pulse"

    let ring = CALayer()
    let core = CALayer()

    var colour = UIColor.red {
        didSet { paint() }
    }

    var isMoving = false {
        didSet { animate() }
    }

    override init(frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
        let side = frame.width
        ring.bounds = CGRect(x: 0, y: 0, width: side * 2, height: side * 2)
        core.bounds = CGRect(x: 0, y: 0, width: side, height: side)
        ring.cornerRadius = side
        core.cornerRadius = side / 2
        ring.opacity = 0.25
        layer.addSublayer(ring)
        layer.addSublayer(core)
        paint()
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError("Made in code only")
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        let middle = CGPoint(x: bounds.midX, y: bounds.midY)
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        ring.position = middle
        core.position = middle
        CATransaction.commit()
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        animate()
    }

    private func paint() {
        ring.backgroundColor = colour.cgColor
        core.backgroundColor = colour.cgColor
    }

    private func animate() {
        guard isMoving, window != nil else {
            ring.removeAllAnimations()
            return
        }
        guard ring.animation(forKey: Self.pulse) == nil else { return }
        let grow = CABasicAnimation(keyPath: "transform.scale")
        grow.fromValue = 0.5
        grow.toValue = 1.15
        let fade = CABasicAnimation(keyPath: "opacity")
        fade.fromValue = 0.5
        fade.toValue = 0
        let both = CAAnimationGroup()
        both.animations = [grow, fade]
        both.duration = 2
        both.repeatCount = .infinity
        // Every dot counts from the same moment, so they pulse together. It stays when the app comes back.
        both.beginTime = 1
        both.isRemovedOnCompletion = false
        ring.add(both, forKey: Self.pulse)
    }
}
