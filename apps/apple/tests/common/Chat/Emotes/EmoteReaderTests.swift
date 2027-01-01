import QuartzCore
import Foundation
import Testing

@testable import LurkApple

struct EmoteReaderTests {
    private let colours: [UInt32] = [0xFF0000, 0x00FF00, 0x0000FF]

    @Test func everyPictureOfAGifIsInTheSheet() throws {
        let gif = try EmoteSamples.gif(colours, seconds: [0.1, 0.2, 0.3])
        let sheet = try #require(EmoteReader.sheet(gif, pixels: 30))
        #expect([30, 30, 3] as [Int] == [sheet.width, sheet.height, sheet.windows.count])
        #expect(sheet.ends.map { ($0 * 100).rounded() } == [10, 30, 60])
        for (index, wanted) in [[255, 0, 0, 255], [0, 255, 0, 255], [0, 0, 255, 255]].enumerated() {
            let middle = try #require(sheet.still(index)).middle()
            #expect(zip(middle, wanted).allSatisfy { abs($0 - $1) < 8 }, "\(index): \(middle)")
        }
    }

    @Test func theRightPictureShowsAtEachMoment() throws {
        let sheet = try #require(
            EmoteReader.sheet(try EmoteSamples.gif(colours, seconds: [0.1, 0.2, 0.3]), pixels: 30))
        let shown = [0, 0.05, 0.15, 0.25, 0.35, 0.55, 0.65, 600.15].map { sheet.picture(at: $0) }
        #expect(shown == [0, 0, 1, 1, 2, 2, 0, 1])
    }

    @Test func aSmallEmoteIsNotMadeBigger() throws {
        let sheet = try #require(EmoteReader.sheet(try EmoteSamples.file("still.webp"), pixels: 300))
        #expect([96, 64, 1] as [Int] == [sheet.width, sheet.height, sheet.windows.count])
        #expect(!sheet.moves)
        #expect(sheet.picture(at: 12) == 0)
    }

    @Test func movingWebPBecomesASheet() throws {
        let sheet = try #require(EmoteReader.sheet(try EmoteSamples.file("moving-lossy.webp"), pixels: 32))
        #expect([48, 32, 8] as [Int] == [sheet.width, sheet.height, sheet.windows.count])
        #expect(abs(sheet.seconds - 0.56) < 0.001)
    }

    @Test func otherKindsOfPictureAreNotRead() throws {
        #expect(EmoteReader.sheet(try EmoteSamples.file("still.avif"), pixels: 84) == nil)
        #expect(EmoteReader.sheet(Data("<svg/>".utf8), pixels: 84) == nil)
    }

    @Test func tooManyPicturesAreThinnedOutAndTakeAsLongAsBefore() throws {
        let gif = try EmoteSamples.gif(
            (0..<60).map { UInt32($0 * 4) }, seconds: Array(repeating: 0.05, count: 60), width: 60, height: 60)
        let sheet = try #require(
            EmoteReader.sheet(gif, pixels: 60, limits: EmoteReader.Limits(bytes: 300_000)))
        #expect(sheet.bytes <= 300_000)
        #expect((8...20).contains(sheet.windows.count))
        #expect(abs(sheet.seconds - 3) < 0.001)
    }

    @Test(arguments: [(28, 28), (84, 84), (252, 84), (1, 1), (2047, 84), (400, 1000)])
    func aSheetStaysWithinItsLimit(width: Int, height: Int) throws {
        let plan = SheetPlan(width: width, height: height, bytes: 4 << 20)
        #expect(plan.most >= 1)
        guard plan.most > 1 else { return }
        let canvas = try #require(plan.canvas(for: plan.most))
        #expect(canvas.bytesPerRow * canvas.height <= 4 << 20)
        #expect(canvas.width <= 2048)
        #expect(plan.most * (width + 1) * (height + 1) * 4 > 2 << 20)
    }

    @Test func aTimeThatWasNeverSetIsATenth() {
        #expect(
            EmoteReader.pick([0.1, 0.1], most: 9) == [.init(index: 0, seconds: 0.1), .init(index: 1, seconds: 0.1)])
    }

    @Test func whatIsReadyWhenTheTimeIsUpIsShown() throws {
        let gif = try EmoteSamples.gif(colours, seconds: [0.1, 0.2, 0.3])
        let sheet = try #require(
            EmoteReader.sheet(gif, pixels: 30, limits: EmoteReader.Limits(time: .zero)))
        #expect(sheet.windows.count == 1)
    }

    // MARK: Effects

    private func colour(_ colour: UInt32, _ effects: EmoteEffects) throws -> [Int] {
        let gif = try EmoteSamples.gif([colour], seconds: [0.1])
        return try #require(EmoteReader.sheet(gif, pixels: 40, effects: effects)?.still(0)).middle()
    }

    @Test func greyHasNoColourAndTheRestHasItsOwn() throws {
        let grey = try colour(0xFF8000, .greyscale)
        #expect(Set(grey.prefix(3)).count == 1)
        let sepia = try colour(0x808080, .sepia)
        #expect(sepia[0] > sepia[1] && sepia[1] > sepia[2])
        let red = try colour(0xC0C0C0, .hyperRed)
        #expect(red[0] > 200 && red[1] < 60)
        #expect(try colour(0x404040, .cursed)[0] < 20)
    }

    /// A still emote goes round all colours too, and comes back to its own.
    @Test func theRainbowGoesRoundOnce() throws {
        let gif = try EmoteSamples.gif([0xFF0000], seconds: [0.1])
        let sheet = try #require(EmoteReader.sheet(gif, pixels: 40, effects: .rainbow))
        #expect(sheet.windows.count == 40)
        #expect(abs(sheet.seconds - 2) < 0.001)
        let first = try #require(sheet.still(0)).middle()
        #expect(first[0] > 240 && first[1] < 20)
        let third = try #require(sheet.still(13)).middle()
        #expect(third[1] > third[0], "A third of the way round, red is green: \(third)")
        let last = try #require(sheet.still(39)).middle()
        #expect(last[0] > 200)
    }

    @Test func theRainbowOfAMovingEmoteEndsWithIt() throws {
        let gif = try EmoteSamples.gif(colours, seconds: [0.3, 0.3, 0.3])
        let sheet = try #require(EmoteReader.sheet(gif, pixels: 40, effects: .rainbow))
        #expect(abs(sheet.seconds - 2.7) < 0.001)
        #expect(sheet.bytes <= 4 << 20)
        let first = try #require(sheet.still(0)).middle()
        #expect(first[0] > 240 && first[1] < 20)
    }

    @Test func anEmoteThatMayFlashIsStill() throws {
        let gif = try EmoteSamples.gif(colours, seconds: [0.1, 0.1, 0.1])
        #expect(EmoteReader.sheet(gif, pixels: 40, effects: .still)?.windows.count == 1)
    }

    @Test func aBlurredEmoteShowsNothingOfItself() throws {
        let file = try EmoteSamples.file("moving-lossy.webp")
        let clear = try #require(EmoteReader.sheet(file, pixels: 64)?.still(0))
        let blurred = try #require(EmoteReader.sheet(file, pixels: 64, effects: .blurred)?.still(0))
        /// The most that two pixels beside each other differ.
        func sharpest(_ picture: CGImage) throws -> Int {
            let pixels = try picture.pixels()
            return (0..<pixels.count - 4).filter { $0 / 4 % picture.width < picture.width - 1 }
                .map { abs(Int(pixels[$0]) - Int(pixels[$0 + 4])) }.max() ?? 0
        }
        #expect(try sharpest(clear) > 100)
        #expect(try sharpest(blurred) < 30)
    }

    @Test func effectsMoveAnEmoteAndStillOnesStay() {
        let size = CGSize(width: 28, height: 28)
        for effect in [EmoteEffects.shake, .rotate, .jam, .bounce, .slide] {
            let poses = [0.03, 0.4].map { EmotePose(effect, size: size, at: $0).transform }
            #expect(!CATransform3DEqualToTransform(poses[0], poses[1]))
        }
        #expect(EmotePose(.flipX).transform.m11 == -1)
        #expect(EmotePose(.growX).transform.m11 == 2)
        #expect(EmotePose(.appear, size: size, at: 0).opacity == 0)
        #expect(!EmoteEffects([.shake, .blurred]).moves)
    }
}
