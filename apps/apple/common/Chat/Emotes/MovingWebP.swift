import CoreGraphics
import Foundation
import ImageIO

/// A moving WebP, taken apart into its pictures. iOS 18 begins again at the first picture for every one that is asked
/// for, which takes seconds for a long emote. So each piece becomes a still file of its own, the system reads that, and
/// the pieces are laid over each other here. The files come from the internet: whatever doesn't fit ends the reading.
struct MovingWebP {
    struct Piece: Equatable {
        /// From the bottom left, as Core Graphics counts.
        let place: CGRect
        let seconds: Double
        /// Laid over what is there. Else it takes its place, see-through parts too.
        let blends: Bool
        /// Its place is emptied before the next one.
        let clears: Bool
        /// Where its picture is in the file.
        fileprivate let bytes: Range<Int>
    }

    private static let longestSide = 2048
    private static let mostPieces = 2000

    let width: Int
    let height: Int
    private(set) var pieces: [Piece] = []
    private let file: Bytes

    /// nil for anything that isn't a moving WebP with at least one whole picture.
    init?(_ data: Data) {
        let file = Bytes(data)
        guard file.count > 30, file.word(0) == "RIFF", file.word(8) == "WEBP", file.word(12) == "VP8X",
            file[20] & 2 != 0
        else { return nil }
        self.file = file
        width = file.number(24, bytes: 3) + 1
        height = file.number(27, bytes: 3) + 1
        guard width <= Self.longestSide, height <= Self.longestSide else { return nil }

        var at = 12
        while at + 8 <= file.count, pieces.count < Self.mostPieces {
            let length = file.number(at + 4, bytes: 4)
            guard length <= file.count - at - 8 else { break }
            if file.word(at) == "ANMF" {
                guard let piece = piece(at + 8..<at + 8 + length) else { break }
                pieces.append(piece)
            }
            at += 8 + length + length % 2
        }
        if pieces.isEmpty { return nil }
    }

    private func piece(_ part: Range<Int>) -> Piece? {
        guard part.count > 24 else { return nil }
        let start = part.lowerBound
        let left = file.number(start, bytes: 3) * 2
        let top = file.number(start + 3, bytes: 3) * 2
        let wide = file.number(start + 6, bytes: 3) + 1
        let high = file.number(start + 9, bytes: 3) + 1
        guard left + wide <= width, top + high <= height else { return nil }
        let flags = file[start + 15]
        return Piece(
            place: CGRect(x: left, y: height - top - high, width: wide, height: high),
            seconds: Double(file.number(start + 12, bytes: 3)) / 1000, blends: flags & 2 == 0, clears: flags & 1 != 0,
            bytes: start + 16..<part.upperBound
        )
    }

    /// The picture of one piece as a file of its own.
    private func still(_ piece: Piece) -> Data {
        var body = Data("WEBP".utf8)
        if file.word(piece.bytes.lowerBound) == "ALPH" {
            // See-through parts kept apart from the picture need the longer head.
            body += Data("VP8X".utf8) + Bytes.little(10, bytes: 4) + Data([16, 0, 0, 0])
            body += Bytes.little(Int(piece.place.width) - 1, bytes: 3)
            body += Bytes.little(Int(piece.place.height) - 1, bytes: 3)
        }
        body += file.data(piece.bytes)
        return Data("RIFF".utf8) + Bytes.little(body.count, bytes: 4) + body
    }

    /// Hands over the pictures in turn, each of them whole, until `show` returns false. Returns how many pieces could
    /// be read. What stood there before stays in place of one that couldn't.
    func each(_ show: (_ index: Int, _ whole: () -> CGImage?) -> Bool) -> Int {
        guard let canvas = CGContext.clear(width: width, height: height) else { return 0 }
        var read = 0
        for (index, piece) in pieces.enumerated() {
            let goesOn = autoreleasepool {
                if let picture = picture(piece) {
                    read += 1
                    canvas.setBlendMode(piece.blends ? .normal : .copy)
                    canvas.draw(picture, in: piece.place)
                }
                let goesOn = show(index) { canvas.makeImage() }
                if piece.clears { canvas.clear(piece.place) }
                return goesOn
            }
            if !goesOn { break }
        }
        return read
    }

    private func picture(_ piece: Piece) -> CGImage? {
        // A small piece can hold a huge picture. It is looked at before anything is unpacked.
        guard let source = CGImageSource.untrusted(still(piece)),
            source.size(at: 0) == piece.place.size
        else { return nil }
        return CGImageSourceCreateImageAtIndex(source, 0, nil)
    }
}

/// Reads numbers and names out of a file, whose parts are little-endian.
private struct Bytes {
    private let all: [UInt8]

    init(_ data: Data) {
        all = [UInt8](data)
    }

    var count: Int { all.count }

    subscript(at: Int) -> UInt8 { all[at] }

    /// 0 behind the end of the file.
    func number(_ at: Int, bytes: Int) -> Int {
        guard at + bytes <= all.count else { return 0 }
        return (0..<bytes).reduce(0) { $0 | Int(all[at + $1]) << (8 * $1) }
    }

    func word(_ at: Int) -> String? {
        at + 4 <= all.count ? String(bytes: all[at..<at + 4], encoding: .ascii) : nil
    }

    func data(_ range: Range<Int>) -> Data { Data(all[range]) }

    static func little(_ number: Int, bytes: Int) -> Data {
        Data((0..<bytes).map { UInt8(number >> (8 * $0) & 255) })
    }
}

extension CGImageSource {
    /// Only the kinds of picture chat uses. Each other one the system knows would be another way in for a bad file.
    private static let kinds: Set<String> = ["org.webmproject.webp", "com.compuserve.gif", "public.png", "public.jpeg"]

    static func untrusted(_ data: Data) -> CGImageSource? {
        let options = [kCGImageSourceShouldCache: false] as CFDictionary
        guard let source = CGImageSourceCreateWithData(data as CFData, options),
            let kind = CGImageSourceGetType(source), kinds.contains(kind as String)
        else { return nil }
        return source
    }

    /// What the file says about itself, without unpacking it.
    func size(at index: Int) -> CGSize? {
        guard let facts = CGImageSourceCopyPropertiesAtIndex(self, index, nil) as? [CFString: Any],
            let width = facts[kCGImagePropertyPixelWidth] as? Int,
            let height = facts[kCGImagePropertyPixelHeight] as? Int
        else { return nil }
        return CGSize(width: width, height: height)
    }
}

extension CGContext {
    /// Empty, in the layout the screen takes without changing it.
    static func clear(width: Int, height: Int) -> CGContext? {
        CGColorSpace(name: CGColorSpace.sRGB).flatMap { space in
            CGContext(
                data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: 0, space: space,
                bitmapInfo: CGImageAlphaInfo.premultipliedFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue
            )
        }
    }
}
