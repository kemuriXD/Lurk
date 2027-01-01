import SwiftUI

/// The logo that says which service a channel is on, in the colour for what it stands on.
struct PlatformLogo: View {
    let service: Service
    var side: CGFloat = 18
    /// nil: the page.
    var ground: Color?
    @Environment(\.colors) private var colors

    var body: some View {
        Icon(name: service == .twitch ? .twitch : .kick, side: side)
            .foregroundStyle(service.logoColour(on: ground ?? colors.background))
    }
}

extension Service {
    /// The colour in which the logo can be seen on `ground`, whatever the theme: a white button is light in the dark
    /// one.
    func logoColour(on ground: Color) -> Color {
        let parts = ground.resolve(in: EnvironmentValues())
        let light = 0.2126 * parts.linearRed + 0.7152 * parts.linearGreen + 0.0722 * parts.linearBlue
        let colors = light > 0.5 ? Tokens.light : Tokens.dark
        return self == .twitch ? colors.twitchLogo : colors.kickLogo
    }
}
