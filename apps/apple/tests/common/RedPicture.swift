import Testing
import UIKit

extension UIWindow {
    /// Where the red preview can be seen.
    func red(rows: Range<Int>? = nil) throws -> CGRect? {
        let image = try #require(picture(scale: 1).cgImage)
        var pixels = [UInt8](repeating: 0, count: image.width * image.height * 4)
        CGContext(
            data: &pixels, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: image.width * 4,
            space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        )?.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        var found: CGRect?
        for row in rows ?? 0..<image.height {
            // Darkened as well, as it is under the controls. The live dots have more green in them.
            for column in stride(from: 0, to: image.width, by: 2) {
                let at = (row * image.width + column) * 4
                guard pixels[at] > 40, pixels[at + 1] < 30, pixels[at] / 3 > pixels[at + 1] else { continue }
                let point = CGRect(x: column, y: row, width: 1, height: 1)
                found = found?.union(point) ?? point
            }
        }
        return found
    }
}
