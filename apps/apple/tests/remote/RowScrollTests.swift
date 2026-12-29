import XCTest

/// One press down is one row: 350 further, and the card with the focus at 184.
@MainActor
final class RowScrollTests: XCTestCase {
    private let top: CGFloat = 184
    private let step: CGFloat = 350

    override func setUp() async throws { continueAfterFailure = false }

    func testEachPressDownMovesTheListByOneRow() {
        let remote = Remote("channels", on: card(0))
        remote.expectTop(of: card(0), at: top)
        for row in 1...20 {
            remote.expectTop(of: card(row * 4), at: top + step)
            remote.press(.down, to: card(row * 4))
            remote.expectTop(of: card(row * 4), at: top)
        }
    }

    func testQuickPressesEndInTheSamePlace() {
        let remote = Remote("channels", on: card(0))
        remote.press(.right, to: card(1))
        remote.press(.down, times: 5)
        remote.expect(card(21))
        remote.expectTop(of: card(21), at: top)
        remote.press(.up, times: 3)
        remote.expect(card(9))
        remote.expectTop(of: card(9), at: top)
    }

    func testQuickPressesAreOneRowEachWhileTheAppIsBusy() {
        let remote = Remote("busy", on: card(0))
        remote.press(.down, times: 6)
        remote.expect(card(24))
        remote.expectTop(of: card(24), at: top)
        remote.press(.up, times: 4)
        remote.expect(card(8))
        remote.expectTop(of: card(8), at: top)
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
        for _ in 0..<30 where !remote.spot(card(116)).exists || !remote.spot(card(116)).hasFocus { remote.press(.down) }
        remote.expect(card(116))
        remote.expectTop(of: card(116), at: top + step)
        remote.press(.up, to: card(112))
        remote.expectTop(of: card(112), at: top)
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
