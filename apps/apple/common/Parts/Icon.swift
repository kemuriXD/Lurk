import SwiftUI

/// The drawn icons, in Assets.xcassets. Each takes the colour it is given.
enum IconName: String {
    case alert = "icon-alert"
    case chat = "icon-chat"
    case check = "icon-check"
    case down = "icon-down"
    case filter = "icon-filter"
    case fullScreen = "icon-full-screen"
    case fullScreenExit = "icon-full-screen-exit"
    case goLive = "icon-go-live"
    case grid = "icon-grid"
    case heart = "icon-heart"
    case kick = "icon-kick"
    case moon = "icon-moon"
    case pause = "icon-pause"
    case person = "icon-person"
    case pip = "icon-pip"
    case play = "icon-play"
    case search = "icon-search"
    case sliders = "icon-sliders"
    case star = "icon-star"
    case twitch = "icon-twitch"
    case wifiOff = "icon-wifi-off"

    // Over a stream on the TV, which are drawn stronger. Only the TV app has them.
    case tvChat = "icon-tv-chat"
    case tvHeart = "icon-tv-heart"
    case tvPause = "icon-tv-pause"
    case tvPlay = "icon-tv-play"
    case tvSliders = "icon-tv-sliders"
    case tvSwitch = "icon-tv-switch"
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
