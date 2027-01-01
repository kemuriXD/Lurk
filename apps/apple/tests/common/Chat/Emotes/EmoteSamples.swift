import CoreGraphics
import Foundation
import ImageIO
import Testing
import UniformTypeIdentifiers

@testable import LurkApple

/// Made-up emotes: a ball that rolls by while a see-through bar grows.
enum EmoteSamples {
    private final class Here {}

    static func file(_ name: String) throws -> Data {
        let url = try #require(Bundle(for: Here.self).url(forResource: name, withExtension: nil))
        return try Data(contentsOf: url)
    }

    /// A moving GIF, each picture in its own colour.
    static func gif(_ colours: [UInt32], seconds: [Double], width: Int = 40, height: Int = 40) throws -> Data {
        let data = NSMutableData()
        let file = try #require(
            CGImageDestinationCreateWithData(data, UTType.gif.identifier as CFString, colours.count, nil))
        for (colour, seconds) in zip(colours, seconds) {
            let facts = [kCGImagePropertyGIFDictionary: [kCGImagePropertyGIFUnclampedDelayTime: seconds]]
            CGImageDestinationAddImage(file, try plain(colour, width, height), facts as CFDictionary)
        }
        #expect(CGImageDestinationFinalize(file))
        return data as Data
    }

    static func plain(_ colour: UInt32, _ width: Int, _ height: Int) throws -> CGImage {
        let canvas = try #require(CGContext.clear(width: width, height: height))
        canvas.setFillColor(
            red: CGFloat(colour >> 16 & 255) / 255, green: CGFloat(colour >> 8 & 255) / 255,
            blue: CGFloat(colour & 255) / 255, alpha: 1)
        canvas.fill(CGRect(x: 0, y: 0, width: width, height: height))
        return try #require(canvas.makeImage())
    }
}

extension CGImage {
    /// Blue, green, red and see-through of every pixel, from the top left.
    func pixels() throws -> [UInt8] {
        let canvas = try #require(CGContext.clear(width: width, height: height))
        canvas.draw(self, in: CGRect(x: 0, y: 0, width: width, height: height))
        let data = try #require(canvas.data)
        return (0..<height).flatMap { row in
            UnsafeRawBufferPointer(start: data + row * canvas.bytesPerRow, count: width * 4)
        }
    }

    /// Red, green, blue and see-through in the middle.
    func middle() throws -> [Int] {
        let all = try pixels()
        let at = (height / 2 * width + width / 2) * 4
        return [Int(all[at + 2]), Int(all[at + 1]), Int(all[at]), Int(all[at + 3])]
    }
}
