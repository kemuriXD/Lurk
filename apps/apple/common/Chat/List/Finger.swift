import UIKit

/// Knows that a finger is down from its first moment. The list itself says so only once it is sure that it is dragged,
/// and until then a row could slide out from under it. It takes nothing from the other gestures.
final class Finger: UIGestureRecognizer, UIGestureRecognizerDelegate {
    private(set) var isDown = false
    private var start = 0.0
    /// How long it is or was down, in seconds.
    private(set) var time = 0.0

    init() {
        super.init(target: nil, action: nil)
        cancelsTouchesInView = false
        delaysTouchesEnded = false
        delegate = self
    }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent) {
        if !isDown { start = event.timestamp }
        isDown = true
        time = 0
    }

    override func touchesEnded(_: Set<UITouch>, with event: UIEvent) {
        time = event.timestamp - start
        state = .failed
    }

    override func touchesCancelled(_: Set<UITouch>, with _: UIEvent) { state = .failed }

    override func reset() {
        super.reset()
        isDown = false
    }

    func gestureRecognizer(
        _: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith _: UIGestureRecognizer
    ) -> Bool { true }
}
