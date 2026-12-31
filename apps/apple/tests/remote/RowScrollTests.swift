import XCTest

/// One press down is one row: 452 further. The first row is at 200, and every one below comes to 72.
@MainActor
final class RowScrollTests: XCTestCase {
    private let first: CGFloat = 200
    private let top: CGFloat = 72
    private let step: CGFloat = 452

    override func setUp() async throws { continueAfterFailure = false }

    func testEachPressDownMovesTheListByOneRow() {
        let remote = Remote("channels", on: card(0))
        remote.expectTop(of: card(0), at: first)
        for row in 1...20 {
            remote.expectTop(of: card(row * 3), at: (row == 1 ? first : top) + step)
            remote.press(.down, to: card(row * 3))
            remote.expectTop(of: card(row * 3), at: top)
        }
    }

    func testQuickPressesEndInTheSamePlace() {
        let remote = Remote("channels", on: card(0))
        remote.press(.right, to: card(1))
        remote.press(.down, times: 5)
        remote.expect(card(16))
        remote.expectTop(of: card(16), at: top)
        remote.press(.up, times: 3)
        remote.expect(card(7))
        remote.expectTop(of: card(7), at: top)
    }

    func testQuickPressesAreOneRowEachWhileTheAppIsBusy() {
        let remote = Remote("busy", on: card(0))
        remote.press(.down, times: 6)
        remote.expect(card(18))
        remote.expectTop(of: card(18), at: top)
        remote.press(.up, times: 4)
        remote.expect(card(6))
        remote.expectTop(of: card(6), at: top)
    }

    func testAHeldButtonEndsInTheSamePlace() throws {
        let remote = Remote("channels", on: card(0))
        XCUIRemote.shared.press(.down, forDuration: 2)
        XCTAssert(remote.wait { remote.spot(card(0)).exists == false }, "The list did not move")
        let held = try XCTUnwrap(settled(remote))
        remote.expectTop(of: held, at: top)
    }

    /// The end of the list: the last row has one above it, so that no more than one row of the screen is empty.
    func testTheListStopsWithItsLastRowInView() {
        let remote = Remote("channels", on: card(0))
        XCUIRemote.shared.press(.down, forDuration: 12)
        for _ in 0..<30 where !remote.spot(card(117)).exists || !remote.spot(card(117)).hasFocus { remote.press(.down) }
        remote.expect(card(117))
        remote.expectTop(of: card(117), at: top + step)
        remote.press(.up, to: card(114))
        remote.expectTop(of: card(114), at: top)
    }

    /// The card that has the focus once it has stopped changing.
    private func settled(_ remote: Remote) -> String? {
        var last = ""
        for _ in 0..<20 {
            let now = remote.focused
            if now == last, !now.isEmpty { return now }
            last = now
            RunLoop.current.run(until: Date(timeIntervalSinceNow: 0.5))
        }
        return nil
    }
}
