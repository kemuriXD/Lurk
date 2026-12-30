import UIKit

/// The brightness of a picture of the whole screen.
struct Pixels {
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

    subscript(column: Int, row: Int) -> Int { Int(grey[row * width + column]) }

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

    /// The first line around `middle` where `columns` differ from the ground in the column `ground`.
    func top(of columns: Range<Int>, around middle: Int, ground: Int) -> Int? {
        (middle - 20..<middle + 20).first { row in
            columns.contains { abs(self[$0, row] - self[ground, row]) > 60 }
        }
    }

    /// The lines between a white row and the grey one below it, from the middle of each.
    func room(at column: Int, from white: Int, to grey: Int) -> Int? {
        guard self[column, white] > 200, self[column, grey] < 100,
            let end = (white..<grey).first(where: { self[column, $0] < 128 })
        else { return nil }
        // The white row ends softly, so what lies between them is what is darker than the grey.
        let ground = self[column, grey] - 8
        guard let dark = (end..<grey).first(where: { self[column, $0] < ground }) else { return 0 }
        return (dark..<grey).first { self[column, $0] >= ground }.map { $0 - end }
    }

    /// The lines with letters at the start of a row, as white as a name is.
    func letters(from top: Int, to bottom: Int) -> ClosedRange<Int>? {
        let found = (top...bottom).filter { row in (84..<340).contains { self[$0, row] > 110 } }
        guard let first = found.first, let last = found.last else { return nil }
        return first...last
    }

    /// Where a card begins under `line`: it is a little brighter than the page.
    func edge(below line: Int) -> Int {
        (line + 5..<line + 90).first { row in (150..<400).allSatisfy { self[$0, row] > self[$0, line + 5] + 5 } } ?? 0
    }
}
