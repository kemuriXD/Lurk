import SwiftUI
import UIKit

/// An arc that turns while something is on its way. Like the live dot it turns on a layer.
struct Spinner: View {
    var side: CGFloat = 28
    var line: CGFloat = 2
    /// How much of the turn a pull has earned, while it is not yet let go. nil: it turns.
    var progress: Double?
    @Environment(\.colors) private var colors
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.holdsStill) private var holdsStill

    var body: some View {
        let turning = progress == nil && !reduceMotion && !holdsStill
        Arc(colour: colors.accent, side: side, line: line, progress: progress, turning: turning)
            .frame(width: side, height: side)
    }
}

private struct Arc: UIViewRepresentable {
    let colour: Color
    let side: CGFloat
    let line: CGFloat
    let progress: Double?
    let turning: Bool

    func makeUIView(context _: Context) -> SpinnerView {
        SpinnerView(line: line, frame: CGRect(x: 0, y: 0, width: side, height: side))
    }

    func updateUIView(_ view: SpinnerView, context _: Context) {
        view.show(UIColor(colour), progress: progress, turning: turning)
    }
}

private final class SpinnerView: UIView {
    private let arc = CAShapeLayer()
    private var isTurning = false

    init(line: CGFloat, frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
        arc.fillColor = nil
        arc.lineWidth = line
        arc.lineCap = .round
        layer.addSublayer(arc)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError("Made in code only")
    }

    func show(_ colour: UIColor, progress: Double?, turning: Bool) {
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        arc.strokeColor = colour.cgColor
        arc.strokeEnd = min(max(progress ?? 1, 0), 1)
        CATransaction.commit()
        isTurning = turning
        turn()
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        let middle = CGPoint(x: bounds.midX, y: bounds.midY)
        // Three quarters of a ring, as wide as the drawing has it.
        let path = UIBezierPath(
            arcCenter: middle, radius: bounds.width * 3 / 8, startAngle: -.pi / 2, endAngle: .pi, clockwise: true
        )
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        arc.frame = bounds
        arc.path = path.cgPath
        CATransaction.commit()
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        turn()
    }

    private func turn() {
        guard isTurning, window != nil else {
            arc.removeAllAnimations()
            return
        }
        guard arc.animation(forKey: "turn") == nil else { return }
        let round = CABasicAnimation(keyPath: "transform.rotation.z")
        round.toValue = 2 * Double.pi
        round.duration = 0.9
        round.repeatCount = .infinity
        round.isRemovedOnCompletion = false
        arc.add(round, forKey: "turn")
    }
}
