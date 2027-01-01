import CoreGraphics
import Foundation

/// All pictures of one emote side by side in a single large one. The next picture is another window onto it, so showing
/// it costs next to nothing, and equal emotes share the one sheet.
final class EmoteSheet: Sendable {
    let image: CGImage
    /// Where each picture is, as a layer's `contentsRect`.
    let windows: [CGRect]
    /// When each picture is over, in seconds from the start.
    let ends: [Double]
    /// One picture, in pixels.
    let width: Int
    let height: Int

    init(image: CGImage, windows: [CGRect], ends: [Double], width: Int, height: Int) {
        self.image = image
        self.windows = windows
        self.ends = ends
        self.width = width
        self.height = height
    }

    var bytes: Int { image.bytesPerRow * image.height }
    var moves: Bool { windows.count > 1 }
    var seconds: Double { ends.last ?? 0 }

    /// Which picture shows at `time`. It goes by one clock, so equal emotes show the same.
    func picture(at time: Double) -> Int {
        guard moves, seconds > 0 else { return 0 }
        let moment = time.truncatingRemainder(dividingBy: seconds)
        var first = 0
        var last = ends.count - 1
        while first < last {
            let middle = (first + last) / 2
            if ends[middle] > moment { last = middle } else { first = middle + 1 }
        }
        return first
    }

    /// One picture by itself.
    func still(_ index: Int) -> CGImage? {
        let window = windows[index]
        let wide = Double(image.width)
        let high = Double(image.height)
        return image.cropping(
            to: CGRect(
                x: (window.minX * wide).rounded(), y: (window.minY * high).rounded(), width: Double(width),
                height: Double(height)))
    }
}

/// Where the pictures of a sheet go.
struct SheetPlan {
    let width: Int
    let height: Int
    let across: Int
    /// The most pictures that stay within the limit.
    let most: Int

    /// A phone's or a TV's graphics take no wider picture without cutting it up.
    private static let widest = 2048

    /// Each picture has one empty pixel to its right and below, so that none shows a line of its neighbour.
    init(width: Int, height: Int, bytes: Int) {
        self.width = width
        self.height = height
        let cell = (width + 1) * 4
        across = max(1, min(Self.widest / (width + 1), bytes / cell / (height + 1)))
        // A row may be padded to a multiple of 64 bytes.
        most = max(1, bytes / (across * cell + 64) / (height + 1)) * across
    }

    func canvas(for count: Int) -> CGContext? {
        let rows = (count + across - 1) / across
        let context = CGContext.clear(width: min(count, across) * (width + 1), height: rows * (height + 1))
        context?.interpolationQuality = .medium
        return context
    }

    /// From the bottom left of `canvas`.
    func place(_ index: Int, in canvas: CGContext) -> CGRect {
        CGRect(
            x: index % across * (width + 1), y: canvas.height - index / across * (height + 1) - height, width: width,
            height: height
        )
    }

    /// The sheet that `canvas` has become, with pictures that end at `ends`.
    func sheet(_ canvas: CGContext, ends: [Double]) -> EmoteSheet? {
        guard let image = canvas.makeImage() else { return nil }
        let wide = Double(canvas.width)
        let high = Double(canvas.height)
        let windows = ends.indices.map { index in
            CGRect(
                x: Double(index % across * (width + 1)) / wide, y: Double(index / across * (height + 1)) / high,
                width: Double(width) / wide, height: Double(height) / high
            )
        }
        return EmoteSheet(image: image, windows: windows, ends: ends, width: width, height: height)
    }
}
