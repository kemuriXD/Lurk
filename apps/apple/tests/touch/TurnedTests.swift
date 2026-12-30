import XCTest

/// The list is as it was left after a stream was sideways.
@MainActor
final class TurnedTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }
    override func tearDown() async throws { XCUIDevice.shared.orientation = .portrait }

    func testTheTitleIsLargeAgainAfterTheButton() {
        let finger = Finger()
        let before = title(finger)
        watch(0, with: finger) { fullScreen(finger) }
        expect(before, finger)
    }

    func testTheTitleIsLargeAgainAfterTurningThePhone() {
        let finger = Finger()
        let before = title(finger)
        watch(0, with: finger) { turn(finger) }
        expect(before, finger)
    }

    func testTheListKeepsItsPlaceAfterTheButton() throws {
        try keepsItsPlace { fullScreen($0) }
    }

    func testTheListKeepsItsPlaceAfterTurningThePhone() throws {
        try keepsItsPlace { turn($0) }
    }

    private func keepsItsPlace(_ act: (Finger) -> Void) throws {
        let finger = Finger()
        for _ in 0..<3 { finger.app.swipeUp() }
        let row = try XCTUnwrap((10..<100).first { finger.row($0).exists && finger.row($0).frame.minY > 250 })
        XCTAssert(finger.standsStill(finger.row(row)), "The list keeps moving")
        let before = finger.row(row).frame.minY
        watch(row, with: finger) { act(finger) }
        let isBack = finger.wait(for: 5) { finger.row(row).exists && abs(finger.row(row).frame.minY - before) < 1 }
        XCTAssert(isBack, "Row \(row) was at \(before). Now the list begins with \(finger.firstRows(3))")
    }

    /// Opens a channel, does something with it, and closes it again.
    private func watch(_ row: Int, with finger: Finger, _ act: () -> Void) {
        finger.row(row).tap()
        XCTAssert(finger.wait { finger.app.buttons["Full screen"].firstMatch.isHittable }, "There is no stream")
        act()
        control("Close stream", finger)
        XCTAssert(finger.wait { finger.filter.isHittable }, "The list is not back")
    }

    private func fullScreen(_ finger: Finger) {
        control("Full screen", finger)
        XCTAssert(finger.wait { isSideways(finger) }, "The screen did not turn")
        control("Exit full screen", finger)
        XCTAssert(finger.wait { !isSideways(finger) }, "The screen did not turn back")
    }

    private func turn(_ finger: Finger) {
        XCUIDevice.shared.orientation = .landscapeLeft
        XCTAssert(finger.wait { isSideways(finger) }, "The screen did not turn")
        XCUIDevice.shared.orientation = .portrait
        XCTAssert(finger.wait { !isSideways(finger) }, "The screen did not turn back")
    }

    private func isSideways(_ finger: Finger) -> Bool {
        let size = finger.app.windows.firstMatch.frame.size
        return size.width > size.height
    }

    /// They go away by themselves while a stream plays. A tap brings them back.
    private func control(_ name: String, _ finger: Finger) {
        let button = finger.app.buttons[name].firstMatch
        if !button.isHittable {
            finger.app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.2)).tap()
            XCTAssert(finger.wait { button.isHittable }, "There is no \(name)")
        }
        // While the screen turns, a tap would go to where the button was a moment ago.
        XCTAssert(finger.standsStill(button), "\(name) keeps moving")
        button.tap()
    }

    private func title(_ finger: Finger) -> CGRect {
        finger.app.navigationBars.staticTexts["Browse"].firstMatch.frame
    }

    private func expect(_ title: CGRect, _ finger: Finger) {
        let isBack = finger.wait(for: 5) { self.title(finger) == title }
        XCTAssert(isBack, "The title was at \(title) and is at \(self.title(finger))")
        XCTAssertEqual(finger.firstRows(1), ["Channel0"])
    }
}
