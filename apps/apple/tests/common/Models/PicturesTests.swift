import Testing
import UIKit

@testable import LurkApple

@MainActor
struct PicturesTests {
    /// Answers with a picture of 400 x 200, and counts how often it was asked.
    private actor Server {
        private(set) var asked = 0
        var isDown = false

        func goDown(_ isDown: Bool) { self.isDown = isDown }

        func answer() async throws -> Data {
            asked += 1
            try await Task.sleep(for: .milliseconds(20))
            if isDown { throw URLError(.timedOut) }
            return await MainActor.run { plainPicture(width: 400, height: 200) }
        }
    }

    private let server = Server()
    private let address = URL(fileURLWithPath: "/pictures/a.jpg")

    private func pictures(now: @escaping () -> ContinuousClock.Instant = { .now }) -> Pictures {
        Pictures(now: now) { [server] _ in try await server.answer() }
    }

    @Test func oneAddressIsFetchedOnce() async {
        let pictures = pictures()
        async let first = pictures.load(address, pixels: 100)
        async let second = pictures.load(address, pixels: 100)
        let both = await [first, second]
        #expect(both.allSatisfy { $0 != nil })
        _ = await pictures.load(address, pixels: 100)
        #expect(await server.asked == 1)
        #expect(pictures.cached(address) != nil)
    }

    @Test func isMadeNoBiggerThanItIsShown() async throws {
        let picture = try #require(await pictures().load(address, pixels: 100))
        #expect(max(picture.size.width, picture.size.height) * picture.scale <= 100)
    }

    @Test func aFailedPictureIsAskedForAgain() async {
        let pictures = pictures()
        await server.goDown(true)
        #expect(await pictures.load(address, pixels: 100) == nil)
        await server.goDown(false)
        #expect(await pictures.load(address, pixels: 100) != nil)
        #expect(await server.asked == 2)
    }

    @Test func anOldPictureIsShownWhileItIsFetchedAgain() async {
        var now = ContinuousClock.now
        let pictures = pictures { now }
        _ = await pictures.load(address, pixels: 100)
        now += .seconds(6 * 60)
        #expect(pictures.cached(address) != nil)
        await server.goDown(true)
        #expect(await pictures.load(address, pixels: 100) != nil)
        #expect(await server.asked == 2)
    }
}

@MainActor
func plainPicture(width: CGFloat, height: CGFloat, colour: UIColor = .darkGray) -> Data {
    let format = UIGraphicsImageRendererFormat()
    format.scale = 1
    let size = CGSize(width: width, height: height)
    return UIGraphicsImageRenderer(size: size, format: format).pngData { context in
        colour.setFill()
        context.fill(CGRect(origin: .zero, size: size))
    }
}
