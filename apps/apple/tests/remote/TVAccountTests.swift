import XCTest

/// The rows of the menu and the box above them, measured in the picture: the system adds room of its own around them.
@MainActor
final class TVAccountTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }

    /// The row that has the focus is the white one.
    func testSignInIsAsLargeAsARowAndInLineWithIt() throws {
        guard #available(tvOS 27, *) else { throw XCTSkip("The menu has no room for it") }
        let remote = Remote("channels", on: card(0))
        remote.press(.menu, toMenu: "Browse")
        // It still grows when the focus is already there.
        var found: [Box] = []
        XCTAssert(
            remote.wait {
                let before = found
                found = boxes(in: remote)
                return found.count == 2 && found == before
            })
        let (box, row) = try (XCTUnwrap(found.first), XCTUnwrap(found.last))
        XCTAssertEqual(box.left, row.left, accuracy: 1)
        XCTAssertEqual(box.right, row.right, accuracy: 1)
        // The white ends softly.
        XCTAssertEqual(box.bottom - box.top, row.bottom - row.top, accuracy: 2)
        XCTAssertEqual(box.corner, row.corner, accuracy: 2)
        XCTAssertEqual(box.picture, row.picture, accuracy: 4)
        XCTAssertEqual(box.name, row.name, accuracy: 2)
        // Three steps of 86.
        XCTAssertEqual(row.top - box.top, 258, accuracy: 2)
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

    private struct Box: Equatable {
        let left: Int
        let right: Int
        let top: Int
        let bottom: Int
        /// How far in its side is, 4 below its upper edge.
        let corner: Int
        /// Where the picture and the name begin.
        let picture: Int
        let name: Int
    }

    /// The account and the white row.
    private func boxes(in remote: Remote) -> [Box] {
        guard let rows = frames(in: remote), let seen = Pixels(remote.app.screenshot().image) else { return [] }
        return [rows[0], rows[3]].map { row in
            let middle = Int(row.midY)
            let high = seen.down(from: middle, at: 320)
            let sides = seen.across(from: 320, at: middle)
            return Box(
                left: seen.across(from: 60, at: middle).lowerBound, right: sides.upperBound, top: high.lowerBound,
                bottom: high.upperBound, corner: seen.across(from: 320, at: high.lowerBound + 4).lowerBound,
                picture: seen.start(in: 66..<104, lines: high, ground: 320),
                name: seen.start(in: 110..<160, lines: high, ground: 320))
        }
    }

    /// Where the first letter of each row begins, and how much there is between the white and the grey one.
    private func spacing(in remote: Remote) -> (tops: [Int], room: Int)? {
        guard let rows = frames(in: remote)?.dropFirst(), let picture = Pixels(remote.app.screenshot().image)
        else { return nil }
        let tops = rows.compactMap { picture.top(of: 118..<136, around: Int($0.midY), ground: 300) }
        let room = picture.room(at: 300, from: Int(rows[2].midY), to: Int(rows[3].midY))
        return room.flatMap { tops.count == rows.count ? (tops, $0) : nil }
    }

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
}
