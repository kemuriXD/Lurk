import XCTest

/// The rows of the menu and the line above them, measured in the picture: the system adds room of its own around them.
@MainActor
final class TVAccountTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }

    func testAccountIsInLineWithTheRowsAndHasNoTime() throws {
        guard #available(tvOS 27, *) else { throw XCTSkip("The menu has no room for it") }
        let remote = Remote("channels", on: card(0))
        remote.press(.menu, toMenu: "Browse")
        // It still grows when the focus is already there.
        var lines: [[Range<Int>]]?
        XCTAssert(
            remote.wait {
                let before = lines
                lines = inks(in: remote)
                return lines != nil && lines == before
            })
        let account = try XCTUnwrap(lines?.first)
        let rows = try XCTUnwrap(lines?.dropFirst())
        XCTAssertEqual(account.count, 2, "Only the icon and the name: \(account)")
        for row in rows {
            XCTAssertEqual(account[1].lowerBound, row[1].lowerBound, accuracy: 1)
            XCTAssertEqual(middle(of: account[0]), middle(of: row[0]), accuracy: 1)
        }
        XCTAssertEqual(CGFloat(account[0].count), 40, accuracy: 2)
        XCTAssertGreaterThanOrEqual(account[1].lowerBound - account[0].upperBound, 12)
    }

    /// White for the focus, and grey for the current page right below it.
    func testRowsHaveRoomAndAreEvenlySpaced() throws {
        guard #available(tvOS 27, *) else { throw XCTSkip("The system keeps its own room there") }
        let remote = Remote("channels", on: card(0))
        remote.press(.menu, toMenu: "Browse")
        remote.press(.up, toMenu: "Following")
        var measured: (tops: [Int], room: Int)?
        XCTAssert(
            remote.wait {
                let before = measured
                measured = spacing(in: remote)
                return measured.map { $0.tops == before?.tops && $0.room == before?.room } ?? false
            })
        let (tops, room) = try XCTUnwrap(measured)
        XCTAssertEqual(room, 16, accuracy: 2)
        let steps = zip(tops.dropFirst(), tops).map { $0 - $1 }
        // A round letter reaches a little higher than a straight one.
        for step in steps { XCTAssertEqual(step, 86, accuracy: 2, "\(steps)") }
    }

    /// Where the first letter of each line begins, and how much there is between the white and the grey row.
    private func spacing(in remote: Remote) -> (tops: [Int], room: Int)? {
        guard let lines = frames(in: remote), let picture = Pixels(remote.app.screenshot().image) else { return nil }
        let tops = lines.compactMap { picture.top(of: 118..<136, around: Int($0.midY), ground: 300) }
        let room = picture.room(at: 300, from: Int(lines[2].midY), to: Int(lines[3].midY))
        return room.flatMap { tops.count == lines.count ? (tops, $0) : nil }
    }

    private func middle(of ink: Range<Int>) -> CGFloat { CGFloat(ink.lowerBound + ink.upperBound) / 2 }

    /// The account and the rows. nil: not all of them are there yet. They are looked for in one go, because the system
    /// closes its menu after some seconds without a press.
    private func frames(in remote: Remote) -> [CGRect]? {
        guard let page = try? remote.app.snapshot() else { return nil }
        var found: [String: CGRect] = [:]
        func look(in element: any XCUIElementSnapshot) {
            let isAccount = element.label == "Sign in"
            // The button that the menu grew out of is called like the current page, but isn't as high as a row.
            if found[element.label] == nil, isAccount ? element.elementType == .staticText : element.frame.height > 50 {
                found[element.label] = element.frame
            }
            element.children.forEach(look)
        }
        look(in: page)
        let lines = ["Sign in", "Spotlight", "Following", "Browse"].compactMap { found[$0] }
        return lines.count == 4 ? lines : nil
    }

    /// What stands in each line of the menu from left to right, in pixels.
    private func inks(in remote: Remote) -> [[Range<Int>]]? {
        guard let lines = frames(in: remote), let picture = Pixels(remote.app.screenshot().image) else { return nil }
        let found = lines.map { picture.inks(at: Int($0.midY), from: 58, to: 366) }
        return found.allSatisfy { $0.count > 1 } ? found : nil
    }
}
