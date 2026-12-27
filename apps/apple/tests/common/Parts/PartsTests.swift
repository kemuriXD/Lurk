import LurkShared
import SwiftUI
import Testing

@testable import LurkApple

/// Review focus 4: a row keeps its height whatever a channel puts in it.
@MainActor
struct StreamRowTests {
    static let hard: [Lurk.core.model.Stream] = [
        sampleStream(picture: nil),
        sampleStream(title: String(repeating: "🎄", count: 200)),
        sampleStream("قناة_تجريبية_طويلة_جدا_للاختبار", title: "بث مباشر الآن", category: "دردشة"),
        sampleStream(String(repeating: "Longname", count: 12), category: String(repeating: "Category ", count: 20)),
        sampleStream(title: "", category: nil, viewers: 0),
    ]

    @Test(arguments: hard.indices)
    func aRowIsSeventyFourHighAndAsWideAsItIsGiven(index: Int) {
        let size = measure(StreamRow(row: StreamRowModel(Self.hard[index])) {}, width: 362)
        #expect(size == CGSize(width: 362, height: 74))
    }

    @Test func aRowGrowsWithLargerText() {
        let row = StreamRow(row: StreamRowModel(sampleStream())) {}.environment(\.dynamicTypeSize, .xxxLarge)
        let size = measure(row, width: 362)
        #expect(size.height > 80)
        #expect(size.width == 362)
    }

    private func measure(_ view: some View, width: CGFloat) -> CGSize {
        let host = UIHostingController(rootView: view)
        host.safeAreaRegions = []
        let size = host.sizeThatFits(in: CGSize(width: width, height: .greatestFiniteMagnitude))
        return CGSize(width: size.width.rounded(), height: size.height.rounded())
    }
}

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
