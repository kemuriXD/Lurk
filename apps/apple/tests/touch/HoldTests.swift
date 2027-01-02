import XCTest

/// Lines that are held and tapped with a real finger, in a chat that moves.
@MainActor
final class HoldTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = true }

    func testALineIsHeldInAChatThatMoves() { holds(perSecond: 11) }
    func testALineIsHeldInAVeryBusyChat() { holds(perSecond: 40) }

    /// Where the finger comes down and when, nobody knows. So it does that a few times.
    private func holds(perSecond: Int) {
        let finger = chat(perSecond: perSecond)
        let field = finger.app.descendants(matching: .any)["Sign in to chat"].firstMatch
        let window = finger.app.windows.firstMatch
        let corner = window.coordinate(withNormalizedOffset: .zero)
        for round in 0..<12 {
            let place = CGVector(dx: 60, dy: field.frame.minY - 60 - CGFloat(round) * 17)
            corner.withOffset(place).press(forDuration: 0.8)
            let menu = finger.app.buttons.matching(
                NSPredicate(format: "label BEGINSWITH 'About ' OR label == 'All highlights'")
            ).firstMatch
            XCTAssert(finger.wait(for: 3) { menu.exists }, "Nothing opened in round \(round)")
            XCTAssert(finger.app.state == .runningForeground)
            closes(menu, in: finger, round)
        }
    }

    /// A tap beside the menu closes it. An app that gets no time for seconds misses that tap, and the menu takes the
    /// next one. So there is another, but only where the tap or a look at the app took long: a menu that stays open
    /// while the app is quick is a fault.
    private func closes(_ menu: XCUIElement, in finger: Finger, _ round: Int) {
        var looks: [TimeInterval] = []
        for _ in 0..<4 {
            looks = []
            let start = Date()
            finger.app.windows.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.2)).tap()
            let tap = -start.timeIntervalSinceNow
            let isClosed = finger.wait(for: 3) {
                let start = Date()
                let isGone = !menu.exists
                looks.append(-start.timeIntervalSinceNow)
                return isGone
            }
            // One that closes late is gone by now.
            if isClosed || !menu.exists { return }
            if tap < 3, looks.allSatisfy({ $0 < 1.5 }) { break }
        }
        XCTFail("It didn't close in round \(round). The longest look took \(looks.max() ?? 0) s")
    }

    func testWhoWroteALineIsLookedUpAndHidden() {
        let finger = chat(perSecond: 1)
        let corner = finger.app.windows.firstMatch.coordinate(withNormalizedOffset: .zero)
        let field = finger.app.descendants(matching: .any)["Sign in to chat"].firstMatch
        let about = finger.app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'About '")).firstMatch
        for step in 0..<6 where !about.exists {
            corner.withOffset(CGVector(dx: 60, dy: field.frame.minY - 30 - CGFloat(step) * 30)).press(forDuration: 0.8)
            _ = finger.wait(for: 2) { about.exists }
        }
        about.tap()
        let history = finger.app.buttons["Full history"].firstMatch
        XCTAssert(finger.wait(for: 5) { history.isHittable }, "There is no card")
        history.tap()
        let back = finger.app.buttons["Back"].firstMatch
        XCTAssert(finger.wait(for: 5) { back.isHittable }, "There is no history")
        back.tap()
        let hide = finger.app.buttons["Hide"].firstMatch
        XCTAssert(finger.wait(for: 5) { hide.isHittable })
        hide.tap()
        XCTAssert(finger.wait(for: 4) { finger.app.buttons["Undo"].firstMatch.isHittable }, "It can't be had back")
    }

    private func chat(perSecond: Int) -> Finger {
        let finger = Finger(chat: perSecond)
        finger.row(0).tap()
        let line = finger.app.descendants(matching: .any)["Sign in to chat"].firstMatch
        XCTAssert(finger.wait { line.isHittable }, "There is no chat")
        RunLoop.current.run(until: Date(timeIntervalSinceNow: 2))
        return finger
    }
}
