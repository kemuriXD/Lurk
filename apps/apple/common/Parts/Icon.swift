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
    case person = "icon-person"
    case pip = "icon-pip"
    case search = "icon-search"
    case sliders = "icon-sliders"
    case star = "icon-star"
    case twitch = "icon-twitch"
    case wifiOff = "icon-wifi-off"

    // Chat
    case announcement = "icon-mega"
    case at = "icon-at"
    case bits = "icon-bits"
    case bolt = "icon-bolt"
    case clock = "icon-clock"
    case close = "icon-close"
    case contrast = "icon-contrast"
    case copy = "icon-copy"
    case eyeOff = "icon-eye-off"
    case flame = "icon-flame"
    case fold = "icon-fold"
    case gift = "icon-gift"
    case kicks = "icon-kicks"
    case left = "icon-left"
    case more = "icon-more"
    case move = "icon-move"
    case open = "icon-open"
    case people = "icon-people"
    case phone = "icon-phone"
    case pin = "icon-pin"
    case poll = "icon-poll"
    case raid = "icon-raid"
    case reply = "icon-reply"
    case right = "icon-right"
    case shield = "icon-shield"
    case smile = "icon-smile"
    case spark = "icon-spark"
    case sync = "icon-sync"
    case toNewest = "icon-to-newest"
    case train = "icon-train"
    case unfold = "icon-unfold"

    // The settings of chat on the TV
    case alongBottom = "icon-along-bottom"
    case atBottomLeft = "icon-bottom-left"
    case atBottomRight = "icon-bottom-right"
    case atLeft = "icon-at-left"
    case atRight = "icon-at-right"
    case atTopLeft = "icon-top-left"
    case atTopRight = "icon-top-right"
    case background = "icon-background"
    case byHand = "icon-by-hand"
    case docked = "icon-docked"
    case frosted = "icon-frosted"
    case lines = "icon-lines"
    case textSize = "icon-text"
    case up = "icon-up"
    case width = "icon-width"

    // Over a stream on the TV, which are drawn stronger. Only the TV app has them.
    case tvChat = "icon-tv-chat"
    case tvHeart = "icon-tv-heart"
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
