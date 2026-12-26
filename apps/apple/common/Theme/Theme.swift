import SwiftUI

extension EnvironmentValues {
    /// The colours of the theme in use.
    @Entry var colors: ColorTokens = Tokens.dark
}

/// The typeface of both apps. Its files are in Fonts, and Config/App-Info.plist names them.
enum Geist {
    /// Measures are written for a TV of 960 x 540, and Apple TV draws on 1920 x 1080.
    #if os(tvOS)
        static let pointsPerUnit: CGFloat = 2
    #else
        static let pointsPerUnit: CGFloat = 1
    #endif

    /// The name of the file's own style. The four here are the weights in Tokens.
    static func name(_ weight: Font.Weight) -> String {
        switch weight {
        case .bold: "Geist-Bold"
        case .semibold: "Geist-SemiBold"
        case .medium: "Geist-Medium"
        default: "Geist-Regular"
        }
    }

    /// Grows with the text size the viewer has set. Apple TV has no such setting.
    static func font(_ style: TextToken) -> Font {
        .custom(name(style.weight), size: style.size * pointsPerUnit, relativeTo: .body)
    }
}

extension View {
    /// Starts a page in Lurk's colours. Everything inside reads them from `\.colors`.
    func lurkTheme(light: Bool = false) -> some View {
        environment(\.colors, light ? Tokens.light : Tokens.dark)
            .preferredColorScheme(light ? .light : .dark)
    }

    /// Geist as `style` has it. `TextToken.line` needs nothing here, because it is Geist's own height.
    func textStyle(_ style: TextToken) -> some View {
        font(Geist.font(style)).tracking(style.size * style.tracking * Geist.pointsPerUnit)
    }
}
