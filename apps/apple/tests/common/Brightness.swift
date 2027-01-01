import Testing
import UIKit

/// How bright each point of a picture is, from 0 to 1, as contrast is reckoned.
struct Brightness {
    private var points: [Double] = []
    private let width: Int
    private let height: Int
    private let scale: CGFloat

    init(_ image: UIImage) throws {
        let picture = try #require(image.cgImage)
        width = picture.width
        height = picture.height
        scale = image.scale
        var bytes = [UInt8](repeating: 0, count: width * height * 4)
        let context = try #require(
            CGContext(
                data: &bytes, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width * 4,
                space: CGColorSpace(name: CGColorSpace.sRGB) ?? CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            )
        )
        context.draw(picture, in: CGRect(x: 0, y: 0, width: width, height: height))
        let light = (0...255).map { (byte: Int) -> Double in
            let part = Double(byte) / 255
            return part <= 0.04045 ? part / 12.92 : pow((part + 0.055) / 1.055, 2.4)
        }
        points = (0..<(width * height)).map { index in
            0.2126 * light[Int(bytes[index * 4])] + 0.7152 * light[Int(bytes[index * 4 + 1])]
                + 0.0722 * light[Int(bytes[index * 4 + 2])]
        }
    }

    /// Of the brightest there, the words or the icon, to the ground around it. Letters and icons cover less than half
    /// of their room, so the middle one of all points is ground.
    func contrast(in area: CGRect) -> Double {
        let middle = CGRect(
            x: area.midX - min(area.width, 200) / 2 + 4, y: area.midY - 10, width: min(area.width, 200) - 8, height: 20
        )
        var found: [Double] = []
        for row in Int(middle.minY * scale)..<Int(middle.maxY * scale) where (0..<height).contains(row) {
            for column in Int(middle.minX * scale)..<Int(middle.maxX * scale) where (0..<width).contains(column) {
                found.append(points[row * width + column])
            }
        }
        found.sort()
        guard let ink = found.dropLast(found.count / 200).last else { return 0 }
        return (ink + 0.05) / (found[found.count / 2] + 0.05)
    }

    func isWhite(at point: CGPoint) -> Bool {
        let column = Int(point.x * scale)
        let line = Int(point.y * scale)
        return (0..<width).contains(column) && (0..<height).contains(line) && points[line * width + column] > 0.8
    }

    /// Where what has the focus, which is white, begins and ends along a line.
    func white(at line: Int, in columns: Range<Int>) -> ClosedRange<CGFloat>? {
        let line = Int(CGFloat(line) * scale)
        let first = Int(CGFloat(columns.lowerBound) * scale)
        let end = Int(CGFloat(columns.upperBound) * scale)
        return range((first..<end).filter { points[line * width + $0] > 0.8 })
    }

    /// The same from the top down.
    func whiteDown(at column: Int, in lines: Range<Int>? = nil) -> ClosedRange<CGFloat>? {
        let column = Int(CGFloat(column) * scale)
        let lines = lines.map { Int(CGFloat($0.lowerBound) * scale)..<Int(CGFloat($0.upperBound) * scale) }
        return range((lines ?? 0..<height).filter { points[$0 * width + column] > 0.8 })
    }

    private func range(_ found: [Int]) -> ClosedRange<CGFloat>? {
        guard let first = found.first, let last = found.last else { return nil }
        return CGFloat(first) / scale...CGFloat(last + 1) / scale
    }
}
