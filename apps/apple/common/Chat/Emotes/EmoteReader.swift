import CoreGraphics
import Foundation
import ImageIO

/// Makes the sheet of an emote from its file. The file comes from the internet, so everything about it has a limit.
enum EmoteReader {
    struct Limits {
        /// The most memory for one emote.
        var bytes = 4 << 20
        /// The longest it may take. What is ready by then is shown.
        var time = Duration.seconds(6)
    }

    /// A screen shows no more of them, and a shorter time in a file means that it was never set.
    private static let shortest = 0.019
    private static let unset = 0.011
    private static let mostPictures = 2000
    private static let longestSide = 4096
    private static let mostPixels = 4_200_000

    /// nil if it can't be read. `pixels` is how high the emote is on screen; a smaller picture stays as it is.
    static func sheet(_ data: Data, pixels: Int, effects: EmoteEffects = [], limits: Limits = Limits()) -> EmoteSheet? {
        guard let file = open(data) else { return nil }
        let scale = min(1, Double(max(1, min(pixels, 1024))) / file.size.height)
        let width = max(1, min(2047, Int((file.size.width * scale).rounded())))
        let height = max(1, Int((file.size.height * scale).rounded()))
        let plan = SheetPlan(width: width, height: height, bytes: limits.bytes)
        let isStill = effects.contains(.still) || effects.contains(.blurred)
        let kept = isStill ? [Kept(index: 0, seconds: 1)] : pick(file.seconds, most: plan.most)
        guard let plain = draw(file, kept, plan, time: limits.time) else { return nil }
        return plain.recoloured(effects, plan: plan)
    }

    private struct File {
        let size: CGSize
        /// How long each picture shows.
        let seconds: [Double]
        /// Hands over the pictures in turn until told to stop, and returns how many could be read.
        let each: ((Int, () -> CGImage?) -> Bool) -> Int
    }

    private static func open(_ data: Data) -> File? {
        if let webP = MovingWebP(data) {
            return File(
                size: CGSize(width: webP.width, height: webP.height), seconds: webP.pieces.map { shown($0.seconds) },
                each: webP.each
            )
        }
        guard let source = CGImageSource.untrusted(data), let size = source.size(at: 0), size.width >= 1,
            size.height >= 1, max(size.width, size.height) <= CGFloat(longestSide),
            size.width * size.height <= CGFloat(mostPixels)
        else { return nil }
        let count = min(CGImageSourceGetCount(source), mostPictures)
        guard count > 0 else { return nil }
        let seconds = count == 1 ? [1] : (0..<count).map { shown(delay(source, $0)) }
        return File(size: size, seconds: seconds) { show in
            var read = 0
            for index in 0..<count {
                let goesOn = autoreleasepool {
                    show(index) {
                        let picture = CGImageSourceCreateImageAtIndex(source, index, nil)
                        if picture != nil { read += 1 }
                        return picture
                    }
                }
                if !goesOn { break }
            }
            return read
        }
    }

    private static func shown(_ seconds: Double) -> Double { seconds <= unset ? 0.1 : seconds }

    private static func delay(_ source: CGImageSource, _ index: Int) -> Double {
        guard let facts = CGImageSourceCopyPropertiesAtIndex(source, index, nil) as? [CFString: Any] else { return 0 }
        let kinds = [
            (kCGImagePropertyGIFDictionary, kCGImagePropertyGIFUnclampedDelayTime),
            (kCGImagePropertyPNGDictionary, kCGImagePropertyAPNGUnclampedDelayTime),
            (kCGImagePropertyWebPDictionary, kCGImagePropertyWebPUnclampedDelayTime),
        ]
        for (kind, time) in kinds {
            if let own = facts[kind] as? [CFString: Any], let seconds = own[time] as? Double { return seconds }
        }
        return 0
    }

    struct Kept: Equatable {
        let index: Int
        var seconds: Double
    }

    /// Leaves out pictures in between where there are too many. The emote takes as long as before.
    static func pick(_ seconds: [Double], most: Int) -> [Kept] {
        let total = seconds.reduce(0, +)
        var step = max(shortest, total / Double(most))
        while true {
            var kept: [Kept] = []
            for (index, length) in seconds.enumerated() {
                if let last = kept.last, last.seconds < step {
                    kept[kept.count - 1].seconds += length
                } else {
                    kept.append(Kept(index: index, seconds: length))
                }
            }
            if kept.count <= most { return kept }
            step *= 1.1
        }
    }

    private static func draw(_ file: File, _ kept: [Kept], _ plan: SheetPlan, time: Duration) -> EmoteSheet? {
        guard let canvas = plan.canvas(for: kept.count) else { return nil }
        let end = SuspendingClock.now + time
        var ends: [Double] = []
        let read = file.each { index, picture in
            if index == kept[ends.count].index {
                if let picture = picture() { canvas.draw(picture, in: plan.place(ends.count, in: canvas)) }
                ends.append((ends.last ?? 0) + kept[ends.count].seconds)
            }
            return ends.count < kept.count && SuspendingClock.now < end
        }
        return read > 0 ? plan.sheet(canvas, ends: ends) : nil
    }
}
