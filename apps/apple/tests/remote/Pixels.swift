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

    /// How far what is at a point goes on to the left and to the right, until it gets brighter or darker.
    func across(from column: Int, at row: Int) -> ClosedRange<Int> {
        reach(from: column, in: 0..<width) { self[$0, row] }
    }

    /// The same up and down.
    func down(from row: Int, at column: Int) -> ClosedRange<Int> {
        reach(from: row, in: 0..<grey.count / width) { self[column, $0] }
    }

    private func reach(from start: Int, in places: Range<Int>, _ brightness: (Int) -> Int) -> ClosedRange<Int> {
        func goesOn(at place: Int) -> Bool {
            places.contains(place) && abs(brightness(place) - brightness(start)) <= 6
        }
        var (first, last) = (start, start)
        while goesOn(at: first - 1) { first -= 1 }
        while goesOn(at: last + 1) { last += 1 }
        return first...last
    }

    /// The first line around `middle` where `columns` differ from the ground in the column `ground`.
    func top(of columns: Range<Int>, around middle: Int, ground: Int) -> Int? {
        (middle - 20..<middle + 20).first { row in
            columns.contains { abs(self[$0, row] - self[ground, row]) > 60 }
        }
    }

    /// The first of `columns` where something in `lines` differs from the ground in the column `ground`.
    func start(in columns: Range<Int>, lines: ClosedRange<Int>, ground: Int) -> Int {
        let inner = lines.lowerBound + 14...lines.upperBound - 14
        return columns.first { column in inner.contains { abs(self[column, $0] - self[ground, $0]) > 50 } } ?? 0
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

    /// How much dark there is between the logo beside a name and the picture above it.
    func room(aboveLogoAt column: Int, from line: Int) -> Int? {
        guard let logo = (line..<line + 180).first(where: { self[column, $0] > 90 }),
            // The logo begins softly.
            let picture = (line..<logo - 2).last(where: { self[column, $0] > 20 })
        else { return nil }
        return logo - picture - 1
    }

    /// Where a card begins under `line`: it is a little brighter than the page.
    func edge(below line: Int) -> Int {
        (line + 5..<line + 90).first { row in (150..<400).allSatisfy { self[$0, row] > self[$0, line + 5] + 5 } } ?? 0
    }
}
