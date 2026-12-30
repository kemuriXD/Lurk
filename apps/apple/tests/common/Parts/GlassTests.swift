import SwiftUI
import Testing
import UIKit

@testable import LurkApple

@MainActor
struct GlassTests {
    @Test(arguments: [Ground.page, .video], [true, false])
    func glassIsSolidWithLessTransparency(over ground: Ground, onANewSystem hasGlass: Bool) throws {
        let look = GlassLook(over: ground, hasGlass: hasGlass, lessTransparency: true)
        #expect(look == .solid)
        // Nothing of what lies behind comes through: the middle is the same over white and over black.
        #expect(try middle(look, over: .white) == middle(look, over: .black))
        // Which the same drawing shows where something does.
        #expect(try middle(.seeThrough, over: .white) != middle(.seeThrough, over: .black))
    }

    @Test(arguments: [Ground.page, .video]) func eighteenHasNoGlassAndTheSameSize(over ground: Ground) {
        let old = GlassLook(over: ground, hasGlass: false, lessTransparency: false)
        let new = GlassLook(over: ground, hasGlass: true, lessTransparency: false)
        #expect(old == (ground == .page ? .frosted : .seeThrough))
        #expect(new == .glass(dark: ground == .page ? 0 : 0.6))
        for look in [old, new, .solid] {
            #expect(size(look) == CGSize(width: 92, height: 40))
        }
    }

    private func pill(_ look: GlassLook) -> some View {
        Color.clear.frame(width: 92, height: 40).lurkGlass(in: Capsule(), over: .video).environment(\.glassLook, look)
    }

    private func size(_ look: GlassLook) -> CGSize {
        let host = UIHostingController(rootView: pill(look))
        host.safeAreaRegions = []
        return host.sizeThatFits(in: CGSize(width: 400, height: 400))
    }

    /// Drawn into memory of our own. The renderer's own picture comes from the graphics chip, and never arrives on a
    /// machine that only pretends to have one.
    private func middle(_ look: GlassLook, over colour: Color) throws -> [UInt8] {
        let page = ZStack {
            colour
            pill(look)
        }
        let width = 100
        let height = 60
        var pixels = [UInt8](repeating: 0, count: width * height * 4)
        try pixels.withUnsafeMutableBytes { memory in
            let context = try #require(
                CGContext(
                    data: memory.baseAddress, width: width, height: height, bitsPerComponent: 8,
                    bytesPerRow: width * 4, space: CGColorSpaceCreateDeviceRGB(),
                    bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
                )
            )
            ImageRenderer(content: page.frame(width: 100, height: 60)).render { _, draw in draw(context) }
        }
        return (25..<35).flatMap { row in pixels[(row * width + 40) * 4..<(row * width + 60) * 4] }
    }
}
