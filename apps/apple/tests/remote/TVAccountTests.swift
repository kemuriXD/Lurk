import XCTest

/// The rows of the menu and the box above them, measured in the picture: the system adds room of its own around them.
@MainActor
final class TVAccountTests: XCTestCase {
    override func setUp() async throws { continueAfterFailure = false }

    /// On a screen with two points to each of the drawing, where the menu begins at 36.
    func testSignInIsABoxAsWideAsTheMenuWithItsPictureInTheCorner() throws {
        guard #available(tvOS 27, *) else { throw XCTSkip("The menu has no room for it") }
        let remote = Remote("channels", on: card(0))
        remote.press(.menu, toMenu: "Browse")
        // It still grows when the focus is already there.
        var found: Box?
        XCTAssert(
            remote.wait {
                let before = found
                found = frames(in: remote).flatMap { _ in box(in: remote) }
                return found != nil && found == before
            })
        let box = try XCTUnwrap(found)
        XCTAssertEqual(box.left, 52, accuracy: 2)
        XCTAssertEqual(box.right, 376, accuracy: 2)
        XCTAssertEqual(box.top, 52, accuracy: 2)
        XCTAssertEqual(box.bottom, 148, accuracy: 2)
        XCTAssertEqual(box.picture, box.left + 16, accuracy: 2)
        // The letter has some room of its own before it.
        XCTAssertEqual(box.name, box.left + 104 + 6, accuracy: 3)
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
        /// Where the picture and the name begin.
        let picture: Int
        let name: Int
    }

    private func box(in remote: Remote) -> Box? {
        guard let seen = Pixels(remote.app.screenshot().image) else { return nil }
        // Left of the picture, between it and the name, and right of the name.
        let before = seen.across(from: 60, at: 100)
        let between = seen.across(from: 142, at: 100)
        let after = seen.across(from: 320, at: 100)
        let high = seen.down(from: 100, at: 320)
        return Box(
            left: before.lowerBound, right: after.upperBound + 1, top: high.lowerBound, bottom: high.upperBound + 1,
            picture: before.upperBound + 1, name: between.upperBound + 1)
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
