import SwiftUI
import UIKit

/// The colours of chat as Core Graphics takes them.
struct ChatColours: Sendable {
    let isLight: Bool
    let text: CGColor
    let quiet: CGColor
    let link: CGColor
    /// The viewer's own name, and the box it stands in.
    let myName: CGColor
    let myBox: CGColor

    static let dark = ChatColours(isLight: false, tokens: Tokens.dark, myName: Self.colour(0xFF8B_E6EE))
    static let light = ChatColours(isLight: true, tokens: Tokens.light, myName: UIColor(Tokens.light.accent).cgColor)

    private init(isLight: Bool, tokens: ColorTokens, myName: CGColor) {
        self.isLight = isLight
        text = UIColor(tokens.text).cgColor
        quiet = UIColor(tokens.textQuiet).cgColor
        link = UIColor(tokens.accent).cgColor
        self.myName = myName
        myBox = UIColor(tokens.accent).withAlphaComponent(0.22).cgColor
    }

    static func colour(_ argb: UInt32, by factor: CGFloat = 1) -> CGColor {
        CGColor(
            srgbRed: CGFloat(argb >> 16 & 255) / 255 * factor, green: CGFloat(argb >> 8 & 255) / 255 * factor,
            blue: CGFloat(argb & 255) / 255 * factor, alpha: CGFloat(argb >> 24) / 255
        )
    }

    func colour(_ colour: ChatColorModel) -> CGColor { Self.colour(isLight ? colour.onLight : colour.onDark) }

    /// The words and the icon of a card.
    func head(_ style: ChatStyle) -> CGColor { Self.colour(style.argb, by: isLight ? 0.52 : 1) }

    /// A TV has the picture behind its chat.
    #if os(tvOS)
        private static let cardStrength: CGFloat = 0.22
    #else
        private static let cardStrength: CGFloat = 0.15
    #endif

    func card(_ style: ChatStyle) -> CGColor {
        Self.colour(style.argb).copy(alpha: Self.cardStrength) ?? Self.colour(style.argb)
    }
}

extension ChatStyle {
    fileprivate var argb: UInt32 {
        switch self {
        case .mention, .twitchWatchStreak: 0xFFFF_B454
        case .twitchAnnouncement, .twitchRaid, .kickHost, .kickChatMoving: 0xFF4F_A8FF
        case .firstMessage, .twitchModAnniversary: 0xFF5F_D38D
        case .channelPointsHighlight, .messageEffect, .gigantifiedEmote, .twitchSharedChat, .kickReward, .kickPinned:
            0xFF4F_D1DE
        case .twitchSub, .kickSub, .subOnlyMode: 0xFFA9_70FF
        case .twitchCheer, .kicksGift: 0xFFF5_C451
        case .twitchCharity: 0xFFFF_7AA8
        }
    }

    /// The core has one style for everything about subs. A name has no spaces in it.
    func icon(_ heading: String) -> IconName {
        [.twitchSub, .kickSub].contains(self) && heading.contains(" gifted ") ? .gift : icon
    }

    private var icon: IconName {
        switch self {
        case .mention: .at
        case .twitchAnnouncement: .announcement
        case .twitchRaid, .kickHost: .raid
        case .firstMessage, .twitchCheer, .messageEffect: .spark
        case .twitchSub, .kickSub, .subOnlyMode, .channelPointsHighlight, .kickReward: .star
        case .kicksGift: .gift
        case .twitchWatchStreak: .flame
        case .twitchCharity: .heart
        case .twitchSharedChat: .people
        case .twitchModAnniversary: .shield
        case .kickChatMoving: .move
        case .gigantifiedEmote: .smile
        case .kickPinned: .pin
        }
    }
}

/// The app's icons in a colour, for rows that are drawn away from the main thread.
enum ChatIcons {
    // It may be used from every thread.
    nonisolated(unsafe) private static let made = NSCache<NSString, UIImage>()

    static func icon(_ name: IconName, side: CGFloat, colour: CGColor, scale: CGFloat) -> CGImage? {
        let key = "\(name.rawValue) \(side) \(scale) \(colour.components ?? [])" as NSString
        if let icon = made.object(forKey: key) { return icon.cgImage }
        let format = UIGraphicsImageRendererFormat()
        format.scale = scale
        format.preferredRange = .standard
        let place = CGRect(x: 0, y: 0, width: side, height: side)
        let icon = UIGraphicsImageRenderer(size: place.size, format: format).image { _ in
            UIImage(named: name.rawValue)?.withTintColor(UIColor(cgColor: colour)).draw(in: place)
        }
        made.setObject(icon, forKey: key)
        return icon.cgImage
    }
}
