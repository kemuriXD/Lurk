import SwiftUI
import UIKit

@testable import LurkApple

extension UIColor {
    static let twitchOnDark = UIColor(red: 0xA9 / 255, green: 0x70 / 255, blue: 1, alpha: 1)
    static let twitchOnLight = UIColor(red: 0x91 / 255, green: 0x46 / 255, blue: 1, alpha: 1)
    static let kickOnDark = UIColor(red: 0x53 / 255, green: 0xFC / 255, blue: 0x18 / 255, alpha: 1)
    static let kickOnLight = UIColor(red: 0x1F / 255, green: 0x9A / 255, blue: 0, alpha: 1)
}

/// The colours of the logos that can be seen in a picture, each with how high it is drawn. The soft edge of a logo has
/// a few points in the other colour of its service, so the one with more of them counts.
func logos(in picture: UIImage) -> [UIColor: CGFloat] {
    let services: [[UIColor]] = [[.twitchOnDark, .twitchOnLight], [.kickOnDark, .kickOnLight]]
    return services.reduce(into: [:]) { found, colours in
        let seen = colours.map { (colour: $0, points: picture.points(in: $0)) }
        guard let most = seen.max(by: { $0.points.count < $1.points.count }) else { return }
        found[most.colour] = most.points.frame?.height
    }
}

extension [UIColor: CGFloat] {
    func areAlmost(_ drawn: [UIColor: CGFloat]) -> Bool {
        Set(keys) == Set(drawn.keys) && drawn.allSatisfy { abs((self[$0] ?? 0) - $1) <= $1 / 16 }
    }
}

/// The points of a picture that have one colour.
struct Points {
    var count = 0
    /// Around them and the soft edge above and below, as on an even ground.
    var frame: CGRect?
}

/// What a part looks like in a window of its own.
@MainActor
func picture(of part: some View, size: CGSize, light: Bool = false, scale: CGFloat = 2) throws -> UIImage {
    let window = try testWindow()
    window.frame = CGRect(origin: .zero, size: size)
    let host = UIHostingController(rootView: part.lurkTheme(light: light))
    host.safeAreaRegions = []
    window.rootViewController = host
    window.isHidden = false
    defer { window.isHidden = true }
    window.layoutIfNeeded()
    return window.picture(scale: scale)
}

extension UIImage {
    /// What is drawn in exactly this colour.
    func points(in colour: UIColor) -> Points {
        guard let image = cgImage else { return Points() }
        let (width, height) = (image.width, image.height)
        var bytes = [UInt8](repeating: 0, count: width * height * 4)
        CGContext(
            data: &bytes, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width * 4,
            space: CGColorSpace(name: CGColorSpace.sRGB) ?? CGColorSpaceCreateDeviceRGB(),
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        )?.draw(image, in: CGRect(x: 0, y: 0, width: width, height: height))
        func differs(_ column: Int, _ row: Int, from wanted: [Int], by most: Int) -> Bool {
            let start = (row * width + column) * 4
            return (0..<3).contains { abs(Int(bytes[start + $0]) - wanted[$0]) > most }
        }
        let wanted = (colour.cgColor.components ?? []).prefix(3).map { Int(($0 * 255).rounded()) }
        var (columns, rows): (Set<Int>, Set<Int>) = ([], [])
        var count = 0
        for row in 0..<height {
            for column in 0..<width where !differs(column, row, from: wanted, by: 2) {
                columns.insert(column)
                rows.insert(row)
                count += 1
            }
        }
        guard let left = columns.min(), let right = columns.max(), var top = rows.min(), var bottom = rows.max()
        else { return Points() }
        func isDrawn(in row: Int) -> Bool {
            let beside = (row * width + max(left - 4, 0)) * 4
            let ground = bytes[beside..<beside + 3].map(Int.init)
            return (left...right).contains { differs($0, row, from: ground, by: 24) }
        }
        while top > 0, isDrawn(in: top - 1) { top -= 1 }
        while bottom < height - 1, isDrawn(in: bottom + 1) { bottom += 1 }
        let frame = CGRect(x: left, y: top, width: right - left + 1, height: bottom - top + 1)
        return Points(count: count, frame: frame.applying(CGAffineTransform(scaleX: 1 / scale, y: 1 / scale)))
    }
}
