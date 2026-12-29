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

    private func middle(_ look: GlassLook, over colour: Color) throws -> Data {
        let page = ZStack {
            colour
            pill(look)
        }
        let picture = try #require(ImageRenderer(content: page.frame(width: 100, height: 60)).cgImage)
        let part = try #require(picture.cropping(to: CGRect(x: 40, y: 25, width: 20, height: 10)))
        return try #require(UIImage(cgImage: part).pngData())
    }
}
