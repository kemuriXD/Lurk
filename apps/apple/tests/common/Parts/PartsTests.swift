import SwiftUI
import Testing

@testable import LurkApple

@MainActor
struct LiveDotTests {
    private func shown(moving: Bool) throws -> (UIWindow, LiveDotView) {
        let dot = LiveDotView(frame: CGRect(x: 0, y: 0, width: 7, height: 7))
        dot.isMoving = moving
        let window = try testWindow()
        window.addSubview(dot)
        window.isHidden = false
        return (window, dot)
    }

    @Test func theRingPulsesOnALayerOfItsOwn() throws {
        let (window, dot) = try shown(moving: true)
        defer { window.isHidden = true }
        #expect(dot.ring.animationKeys()?.isEmpty == false)
        #expect(dot.ring.bounds.width == 14)
        #expect(dot.core.bounds.width == 7)
    }

    @Test func aLargerDotHasALargerRing() {
        let dot = LiveDotView(frame: CGRect(x: 0, y: 0, width: 10, height: 10))
        #expect(dot.ring.bounds.width == 20)
        #expect(dot.ring.cornerRadius == 10)
        #expect(dot.core.bounds.width == 10)
        #expect(dot.core.cornerRadius == 5)
    }

    @Test func aStillDotHasNoAnimation() throws {
        let (window, dot) = try shown(moving: false)
        defer { window.isHidden = true }
        #expect(dot.ring.animationKeys() == nil)
        dot.isMoving = true
        #expect(dot.ring.animationKeys()?.isEmpty == false)
        dot.isMoving = false
        #expect(dot.ring.animationKeys() == nil)
    }

    @Test func aPulsingDotDoesNotMakeTheAppDrawAgain() async throws {
        var drawn = 0
        let window = try testWindow()
        window.rootViewController = UIHostingController(rootView: Counted { drawn += 1 })
        window.isHidden = false
        defer { window.isHidden = true }
        await settle(for: 0.3)
        let first = drawn
        await settle(for: 1.5)
        #expect(first > 0)
        #expect(drawn == first)
    }

    private struct Counted: View {
        let drawn: () -> Void

        var body: some View {
            drawn()
            return LiveDot(moving: true)
        }
    }
}

@MainActor
struct AvatarTests {
    @Test func aChannelWithoutAPictureShowsAPerson() throws {
        #expect(try colours(address: nil) > 1)
    }

    /// Nothing is drawn in its place while a picture is on its way.
    @Test func aChannelWithAPictureShowsNoPerson() throws {
        #expect(try colours(address: URL(string: "https://pictures.example/a.png")) == 1)
    }

    /// How many colours the middle of the circle has.
    private func colours(address: URL?) throws -> Int {
        let renderer = ImageRenderer(content: Avatar(address: address, channel: "TWITCH:pixelharbor", side: 44))
        let picture = try #require(renderer.cgImage?.cropping(to: CGRect(x: 14, y: 11, width: 16, height: 22)))
        let data = try #require(picture.dataProvider?.data as Data?)
        let bytes = picture.bitsPerPixel / 8
        let pixels = (0..<picture.height).flatMap { row in
            (0..<picture.width).map { column in
                let start = row * picture.bytesPerRow + column * bytes
                return data.subdata(in: start..<start + bytes)
            }
        }
        return Set(pixels).count
    }
}

struct ComingLaterTests {
    @Test func nothingWhosePageComesLaterIsReady() {
        #expect(ComingLater.allCases.allSatisfy { !$0.isReady })
    }
}
