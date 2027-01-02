import CoreGraphics
import Foundation
import ImageIO
import Testing

@testable import LurkApple

struct MovingWebPTests {
    @Test(arguments: ["moving-lossy.webp", "moving-lossless.webp"])
    func findsEveryPieceAndItsTime(name: String) throws {
        let webP = try #require(MovingWebP(try EmoteSamples.file(name)))
        #expect([96, 64, 8] as [Int] == [webP.width, webP.height, webP.pieces.count])
        let uneven = [0.04, 0.06, 0.08, 0.1, 0.04, 0.06, 0.08, 0.1]
        let seconds = name.contains("lossy") ? uneven : Array(repeating: 0.05, count: 8)
        #expect(webP.pieces.map(\.seconds) == seconds)
        #expect(Set(webP.pieces.map(\.place)).count > 1)
    }

    /// The system reads moving WebP as well. What it shows is right, at least from 27 on.
    @Test(
        .enabled(if: PictureSystem.isThisOne), arguments: ["moving-lossy.webp", "moving-lossless.webp"],
        [nil, 0, 1, 2, 3] as [UInt8?])
    func drawsWhatTheSystemDraws(name: String, flags: UInt8?) throws {
        var data = try EmoteSamples.file(name)
        if let flags { for at in pieces(data) { data[at + 23] = flags } }
        try compare(data, name)
    }

    /// Real emotes can't be part of the tests. Anyone who has some gives their folder.
    @Test(.enabled(if: PictureSystem.isThisOne && Self.folder != nil))
    func drawsRealEmotesAsTheSystemDoes() throws {
        let folder = URL(fileURLWithPath: try #require(Self.folder))
        var compared = 0
        for file in try FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil) {
            let data = try Data(contentsOf: file)
            guard MovingWebP(data) != nil else { continue }
            try compare(data, file.lastPathComponent)
            compared += 1
        }
        print("Compared \(compared) real emotes")
        #expect(compared > 0)
    }

    private static let folder = ProcessInfo.processInfo.environment["LURK_EMOTES"]

    private func compare(_ data: Data, _ name: String) throws {
        let webP = try #require(MovingWebP(data), "\(name)")
        let source = try #require(CGImageSourceCreateWithData(data as CFData, nil))
        #expect(CGImageSourceGetCount(source) == webP.pieces.count, "\(name)")
        var problem: String?
        let read = webP.each { index, picture in
            guard let ours = try? picture()?.pixels(),
                let theirs = try? CGImageSourceCreateImageAtIndex(source, index, nil)?.pixels(),
                ours.count == theirs.count
            else {
                problem = "picture \(index) is missing"
                return false
            }
            // Laying see-through parts over each other rounds a little differently.
            let far = zip(ours, theirs).count { abs(Int($0) - Int($1)) > 6 }
            if far * 500 > ours.count { problem = "picture \(index): \(far) of \(ours.count) differ" }
            return problem == nil
        }
        #expect(problem == nil, "\(name)")
        #expect(read == webP.pieces.count, "\(name)")
    }

    // MARK: Files that are wrong

    @Test func aStillOrAnotherFileIsNotOne() throws {
        #expect(MovingWebP(try EmoteSamples.file("still.webp")) == nil)
        #expect(MovingWebP(try EmoteSamples.gif([0xFF0000, 0xFF], seconds: [0.1, 0.1])) == nil)
        #expect(MovingWebP(Data()) == nil)
        #expect(MovingWebP(Data(repeating: 0, count: 200)) == nil)
    }

    /// Wherever a download breaks off, what has come whole is shown.
    @Test func aFileCutOffAnywhereIsReadAsFarAsItGoes() throws {
        let whole = try EmoteSamples.file("moving-lossy.webp")
        var counts: [Int] = []
        for length in 0...whole.count {
            let count = MovingWebP(whole.prefix(length))?.pieces.count ?? 0
            if counts.last != count { counts.append(count) }
        }
        #expect(counts == Array(0...8))
    }

    /// A slice of a longer file doesn't begin at 0.
    @Test func aSliceIsReadLikeAFile() throws {
        let data = Data([1, 2, 3]) + (try EmoteSamples.file("moving-lossy.webp"))
        #expect(MovingWebP(data.dropFirst(3))?.pieces.count == 8)
    }

    @Test func aPieceOutsideThePictureEndsIt() throws {
        var data = try EmoteSamples.file("moving-lossy.webp")
        let third = pieces(data)[2]
        data[third + 8] = 90
        #expect(MovingWebP(data)?.pieces.count == 2)
    }

    @Test func aPieceThatSaysItIsSmallerThanItIsIsNotUnpacked() throws {
        var data = try EmoteSamples.file("moving-lossy.webp")
        let first = pieces(data)[0]
        data[first + 14] = 10
        let webP = try #require(MovingWebP(data))
        #expect(webP.each { _, _ in true } == 7)
    }

    @Test func aPictureLargerThanAnyEmoteIsRefused() throws {
        var data = try EmoteSamples.file("moving-lossy.webp")
        data.replaceSubrange(24..<27, with: [255, 255, 255])
        #expect(MovingWebP(data) == nil)
    }

    /// Thousands of spoilt files: none may crash, and none may take long.
    @Test(.timeLimit(.minutes(2)))
    func spoiltFilesDoNoHarm() throws {
        var dice = Dice(seed: 7)
        for name in ["moving-lossy.webp", "moving-lossless.webp", "still.webp"] {
            let good = try EmoteSamples.file(name)
            for _ in 0..<400 {
                var data = good
                for _ in 0..<Int.random(in: 1...12, using: &dice) {
                    data[Int.random(in: 0..<data.count, using: &dice)] = UInt8.random(in: 0...255, using: &dice)
                }
                // The heads of the pieces are where a wrong number does most.
                if let at = pieces(good).randomElement(using: &dice) {
                    data[at + Int.random(in: 0..<30, using: &dice)] = UInt8.random(in: 0...255, using: &dice)
                }
                let sheet = EmoteReader.sheet(data, pixels: 84)
                #expect((sheet?.bytes ?? 0) <= 4 << 20)
            }
        }
    }

    /// Where the pieces begin.
    private func pieces(_ data: Data) -> [Int] {
        var at = 12
        var found: [Int] = []
        while at + 8 <= data.count {
            if data[at..<at + 4] == Data("ANMF".utf8) { found.append(at) }
            let length = (0..<4).reduce(0) { $0 | Int(data[at + 4 + $1]) << (8 * $1) }
            at += 8 + length + length % 2
        }
        return found
    }
}

/// Falls the same way in every run.
struct Dice: RandomNumberGenerator {
    private var state: UInt64

    init(seed: UInt64) {
        state = seed
    }

    mutating func next() -> UInt64 {
        state = state &* 6_364_136_223_846_793_005 &+ 1_442_695_040_888_963_407
        return state ^ state >> 31
    }
}
