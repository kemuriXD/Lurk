import SwiftUI

/// What a floating control lies on.
enum Ground {
    case page, video
}

/// How a floating control is drawn. Only this file knows which system has what.
enum GlassLook: Equatable {
    /// The system's own glass, with this much black in it.
    case glass(dark: Double)
    /// Systems before glass, over a page.
    case frosted
    /// The same over a video.
    case seeThrough
    /// Nothing behind it comes through.
    case solid

    /// White text needs this much black behind it to be read on a white picture.
    fileprivate static let darkOverVideo = 0.6

    init(over ground: Ground, hasGlass: Bool, lessTransparency: Bool) {
        self =
            switch ground {
            case _ where lessTransparency: .solid
            case .page: hasGlass ? .glass(dark: 0) : .frosted
            case .video: hasGlass ? .glass(dark: Self.darkOverVideo) : .seeThrough
            }
    }
}

extension EnvironmentValues {
    /// Set to show the look of another system or setting than the one in use.
    @Entry var glassLook: GlassLook?

    /// Whether nothing may shine through.
    var asksForSolid: Bool { accessibilityReduceTransparency || glassLook == .solid }
}

extension View {
    /// Lays a floating control on glass, or on what stands for it.
    func lurkGlass(in shape: some InsettableShape, over ground: Ground) -> some View {
        modifier(LurkGlass(shape: shape, ground: ground))
    }
}

private struct LurkGlass<Outline: InsettableShape>: ViewModifier {
    let shape: Outline
    let ground: Ground
    @Environment(\.colors) private var colors
    @Environment(\.colorScheme) private var scheme
    @Environment(\.glassLook) private var given
    @Environment(\.asksForSolid) private var asksForSolid

    func body(content: Content) -> some View {
        switch look {
        case let .glass(dark):
            if #available(iOS 26, tvOS 26, *) {
                content
                    .background(.black.opacity(dark), in: shape)
                    .glassEffect(.regular, in: shape)
            } else {
                content
            }
        case .frosted:
            content.background(.ultraThinMaterial, in: shape).overlay { edge(0.08) }
        case .seeThrough:
            content.background(.black.opacity(GlassLook.darkOverVideo), in: shape).overlay { edge(0.12) }
        case .solid:
            content.background(colors.surface, in: shape).overlay { edge(0.2) }
        }
    }

    private var look: GlassLook {
        given ?? GlassLook(over: ground, hasGlass: Self.hasGlass, lessTransparency: asksForSolid)
    }

    private static var hasGlass: Bool {
        if #available(iOS 26, tvOS 26, *) { true } else { false }
    }

    private func edge(_ strength: Double) -> some View {
        let isLight = ground == .page && scheme == .light
        return shape.strokeBorder((isLight ? Color.black : .white).opacity(strength), lineWidth: 1)
            .allowsHitTesting(false)
    }
}
