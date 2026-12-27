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

struct ComingLaterTests {
    @Test func nothingWhosePageComesLaterIsReady() {
        #expect(ComingLater.allCases.allSatisfy { !$0.isReady })
    }
}
