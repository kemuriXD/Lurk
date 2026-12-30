import XCTest

/// The line above the rows of the menu, measured in the picture: the system adds room of its own around it.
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

    private func middle(of ink: Range<Int>) -> CGFloat { CGFloat(ink.lowerBound + ink.upperBound) / 2 }

    /// What stands in each line of the menu from left to right, in pixels. nil: not all lines are there yet.
    private func inks(in remote: Remote) -> [[Range<Int>]]? {
        let names = ["Spotlight", "Following", "Browse"]
        // The button that the menu grew out of is called like the current page, but isn't as high as a row.
        let rows = names.compactMap { name in
            remote.app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", name))
                .allElementsBoundByIndex.map(\.frame).first { $0.height > 50 }
        }
        let account = remote.app.staticTexts["Sign in"]
        guard rows.count == names.count, account.exists,
            let picture = Pixels(remote.app.screenshot().image)
        else { return nil }
        let found = ([account.frame] + rows).map { picture.inks(at: Int($0.midY), from: 58, to: 366) }
        return found.allSatisfy { $0.count > 1 } ? found : nil
    }
}

/// The brightness of a picture of the whole screen.
private struct Pixels {
    private var grey: [UInt8]
    private let width: Int

    init?(_ image: UIImage) {
        guard let image = image.cgImage else { return nil }
        width = 1920
        grey = [UInt8](repeating: 0, count: 1920 * 1080)
        CGContext(
            data: &grey, width: width, height: 1080, bitsPerComponent: 8, bytesPerRow: width,
            space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue
        )?.draw(image, in: CGRect(x: 0, y: 0, width: width, height: 1080))
    }

    /// The columns around `line` that differ from its ground, which is what is seen at the right end. Letters and the
    /// parts of an icon are closer to each other than an icon and its name.
    func inks(at line: Int, from start: Int, to end: Int) -> [Range<Int>] {
        var found: [Range<Int>] = []
        for column in start..<end {
            let isInk = (line - 14...line + 14).contains { row in
                abs(Int(grey[row * width + column]) - Int(grey[row * width + end])) > 12
            }
            guard isInk else { continue }
            let room = found.count == 1 ? 5 : 12
            if let last = found.last, column - last.upperBound < room {
                found[found.count - 1] = last.lowerBound..<column + 1
            } else {
                found.append(column..<column + 1)
            }
        }
        return found
    }
}
