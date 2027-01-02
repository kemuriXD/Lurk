import XCTest

/// The edge of chat and two taps on the video, with a real finger.
@MainActor
final class SidewaysChatTouchTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }
    override func tearDown() async throws { XCUIDevice.shared.orientation = .portrait }

    func testTheEdgeIsDraggedOnceItIsHeld() {
        let finger = sideways()
        let edge = { finger.app.buttons["Exit full screen"].firstMatch.frame.maxX + 16 }
        let before = edge()
        let size = finger.app.windows.firstMatch.frame.size
        drag(finger, from: before, by: -50, held: 0.6)
        XCTAssert(
            finger.wait(for: 5) { abs(edge() - (before - 50)) < 3 }, "The edge is at \(edge()), not \(before - 50)")
        drag(finger, from: edge(), by: -300, held: 0.6)
        XCTAssert(finger.wait(for: 5) { abs(edge() - size.width * 0.55) < 3 }, "The edge is at \(edge())")
        drag(finger, from: edge(), by: 400, held: 0.6)
        XCTAssert(finger.wait(for: 5) { abs(edge() - (size.width - 240)) < 3 }, "The edge is at \(edge())")
    }

    func testTwoTapsHideChatAndBringItBack() {
        let finger = sideways()
        let field = finger.app.descendants(matching: .any)["Sign in to chat"].firstMatch
        let pause = finger.app.buttons["Pause"].firstMatch
        XCTAssert(pause.exists && field.exists)
        let video = finger.app.windows.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.35, dy: 0.3))
        video.doubleTap()
        XCTAssert(finger.wait(for: 5) { !field.exists }, "Chat is still there")
        video.doubleTap()
        XCTAssert(finger.wait(for: 5) { field.exists }, "Chat is not back")
        XCTAssert(pause.exists)
    }

    private func sideways() -> Finger {
        let finger = Finger()
        finger.row(0).tap()
        XCTAssert(finger.wait { finger.app.buttons["Full screen"].firstMatch.isHittable }, "There is no stream")
        XCUIDevice.shared.orientation = .landscapeLeft
        let button = finger.app.buttons["Exit full screen"].firstMatch
        let window = finger.app.windows.firstMatch
        XCTAssert(
            finger.wait {
                window.frame.width > window.frame.height && button.exists && window.frame.contains(button.frame)
            },
            "The screen did not turn")
        XCTAssert(finger.standsStill(button))
        return finger
    }

    private func drag(_ finger: Finger, from edge: CGFloat, by way: CGFloat, held: Double) {
        let corner = finger.app.windows.firstMatch.coordinate(withNormalizedOffset: .zero)
        let start = corner.withOffset(CGVector(dx: edge - 3, dy: 120))
        start.press(
            forDuration: held, thenDragTo: start.withOffset(CGVector(dx: way, dy: 0)), withVelocity: .default,
            thenHoldForDuration: 0.3)
    }
}
