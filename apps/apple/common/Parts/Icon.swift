import SwiftUI

/// The drawn icons, in Assets.xcassets. Each takes the colour it is given.
enum IconName: String {
    case alert = "icon-alert"
    case check = "icon-check"
    case filter = "icon-filter"
    case grid = "icon-grid"
    case heart = "icon-heart"
    case kick = "icon-kick"
    case moon = "icon-moon"
    case person = "icon-person"
    case search = "icon-search"
    case twitch = "icon-twitch"
    case wifiOff = "icon-wifi-off"
}

struct Icon: View {
    let name: IconName
    /// The side of the square it is drawn in.
    let side: CGFloat

    var body: some View {
        Image(name.rawValue)
            .resizable()
            .scaledToFit()
            .frame(width: side, height: side)
            .accessibilityHidden(true)
    }
}
