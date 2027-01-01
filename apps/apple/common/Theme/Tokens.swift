// Generated. Change the source instead.
// swift-format-ignore-file

import SwiftUI

struct ColorTokens: Sendable {
    /// Behind everything.
    let background: Color
    /// Barely above the background.
    let surfaceLow: Color
    /// Bars, sheets, notices, quiet buttons and pictures still loading.
    let surface: Color
    /// What is chosen, and buttons on a surface.
    let surfaceHigh: Color
    /// Text and icons; also the fill of the main button and of a focused one.
    let text: Color
    /// On a fill in the text colour.
    let onText: Color
    /// Second lines and icons at rest.
    let textQuiet: Color
    /// Where you are, what is chosen, and waiting.
    let accent: Color
    /// On the accent.
    let onAccent: Color
    /// The live dot.
    let live: Color
    /// The sign-in button only.
    let twitch: Color
    /// On Twitch purple.
    let onTwitch: Color
    /// The sign-in button only.
    let kick: Color
    /// On Kick green.
    let onKick: Color
    /// Twitch's logo by itself.
    let twitchLogo: Color
    /// Kick's logo by itself. The bright green can't be read on white.
    let kickLogo: Color
    /// Text and icons over a picture.
    let onVideo: Color
    /// Second lines over a picture.
    let onVideoQuiet: Color
    /// Behind numbers on a picture.
    let videoLabel: Color
    /// Over the page behind a sheet.
    let dim: Color
}

struct TextToken: Sendable {
    let size: CGFloat
    let weight: Font.Weight
    /// Line height as a multiple of the size. nil: the font's own.
    let line: CGFloat?
    /// Space between letters as a multiple of the size.
    let tracking: CGFloat
}

enum Tokens {
    static let dark = ColorTokens(
        background: Color(.sRGB, red: 0x0E / 255, green: 0x0F / 255, blue: 0x11 / 255),
        surfaceLow: Color(.sRGB, red: 0x14 / 255, green: 0x16 / 255, blue: 0x1A / 255),
        surface: Color(.sRGB, red: 0x1A / 255, green: 0x1C / 255, blue: 0x20 / 255),
        surfaceHigh: Color(.sRGB, red: 0x26 / 255, green: 0x29 / 255, blue: 0x2F / 255),
        text: Color(.sRGB, red: 0xF4 / 255, green: 0xF5 / 255, blue: 0xF7 / 255),
        onText: Color(.sRGB, red: 0x0E / 255, green: 0x0F / 255, blue: 0x11 / 255),
        textQuiet: Color(.sRGB, red: 0xA0 / 255, green: 0xA6 / 255, blue: 0xB0 / 255),
        accent: Color(.sRGB, red: 0x4F / 255, green: 0xD1 / 255, blue: 0xDE / 255),
        onAccent: Color(.sRGB, red: 0x06 / 255, green: 0x26 / 255, blue: 0x2B / 255),
        live: Color(.sRGB, red: 0xFF / 255, green: 0x52 / 255, blue: 0x52 / 255),
        twitch: Color(.sRGB, red: 0x91 / 255, green: 0x46 / 255, blue: 0xFF / 255),
        onTwitch: Color(.sRGB, red: 0xFF / 255, green: 0xFF / 255, blue: 0xFF / 255),
        kick: Color(.sRGB, red: 0x53 / 255, green: 0xFC / 255, blue: 0x18 / 255),
        onKick: Color(.sRGB, red: 0x0B / 255, green: 0x1A / 255, blue: 0x05 / 255),
        twitchLogo: Color(.sRGB, red: 0xA9 / 255, green: 0x70 / 255, blue: 0xFF / 255),
        kickLogo: Color(.sRGB, red: 0x53 / 255, green: 0xFC / 255, blue: 0x18 / 255),
        onVideo: Color(.sRGB, red: 0xF4 / 255, green: 0xF5 / 255, blue: 0xF7 / 255),
        onVideoQuiet: Color(.sRGB, red: 0xD5 / 255, green: 0xD8 / 255, blue: 0xDD / 255),
        videoLabel: Color(.sRGB, red: 0x00 / 255, green: 0x00 / 255, blue: 0x00 / 255, opacity: 0.72),
        dim: Color(.sRGB, red: 0x00 / 255, green: 0x00 / 255, blue: 0x00 / 255, opacity: 0.58)
    )

    static let light = ColorTokens(
        background: Color(.sRGB, red: 0xF7 / 255, green: 0xF8 / 255, blue: 0xFA / 255),
        surfaceLow: Color(.sRGB, red: 0xEF / 255, green: 0xF1 / 255, blue: 0xF4 / 255),
        surface: Color(.sRGB, red: 0xFF / 255, green: 0xFF / 255, blue: 0xFF / 255),
        surfaceHigh: Color(.sRGB, red: 0xE6 / 255, green: 0xE9 / 255, blue: 0xED / 255),
        text: Color(.sRGB, red: 0x14 / 255, green: 0x16 / 255, blue: 0x1A / 255),
        onText: Color(.sRGB, red: 0xFF / 255, green: 0xFF / 255, blue: 0xFF / 255),
        textQuiet: Color(.sRGB, red: 0x5B / 255, green: 0x62 / 255, blue: 0x6D / 255),
        accent: Color(.sRGB, red: 0x0F / 255, green: 0x6B / 255, blue: 0x78 / 255),
        onAccent: Color(.sRGB, red: 0xFF / 255, green: 0xFF / 255, blue: 0xFF / 255),
        live: Color(.sRGB, red: 0xFF / 255, green: 0x52 / 255, blue: 0x52 / 255),
        twitch: Color(.sRGB, red: 0x91 / 255, green: 0x46 / 255, blue: 0xFF / 255),
        onTwitch: Color(.sRGB, red: 0xFF / 255, green: 0xFF / 255, blue: 0xFF / 255),
        kick: Color(.sRGB, red: 0x53 / 255, green: 0xFC / 255, blue: 0x18 / 255),
        onKick: Color(.sRGB, red: 0x0B / 255, green: 0x1A / 255, blue: 0x05 / 255),
        twitchLogo: Color(.sRGB, red: 0x91 / 255, green: 0x46 / 255, blue: 0xFF / 255),
        kickLogo: Color(.sRGB, red: 0x1F / 255, green: 0x9A / 255, blue: 0x00 / 255),
        onVideo: Color(.sRGB, red: 0xF4 / 255, green: 0xF5 / 255, blue: 0xF7 / 255),
        onVideoQuiet: Color(.sRGB, red: 0xD5 / 255, green: 0xD8 / 255, blue: 0xDD / 255),
        videoLabel: Color(.sRGB, red: 0x00 / 255, green: 0x00 / 255, blue: 0x00 / 255, opacity: 0.72),
        dim: Color(.sRGB, red: 0x00 / 255, green: 0x00 / 255, blue: 0x00 / 255, opacity: 0.58)
    )

    enum Space {
        enum Phone {
            static let margin: CGFloat = 20
            static let touch: CGFloat = 48
            static let rowHeight: CGFloat = 74
            static let rowStep: CGFloat = 100
            static let pictureWidth: CGFloat = 132
            static let pictureHeight: CGFloat = 74
            static let pictureCorner: CGFloat = 12
            static let messageGap: CGFloat = 22
        }

        enum TV {
            static let margin: CGFloat = 40
            static let contentStart: CGFloat = 40
            static let contentWidth: CGFloat = 880
            static let firstRow: CGFloat = 100
            static let rowTop: CGFloat = 36
            static let channelStep: CGFloat = 226
            static let cardStep: CGFloat = 300
            static let pictureWidth: CGFloat = 280
            static let pictureHeight: CGFloat = 157
            static let spotlightWidth: CGFloat = 256
            static let spotlightHeight: CGFloat = 144
            static let spotlightCardStep: CGFloat = 276
            static let spotlightTitle: CGFloat = 293
            static let spotlightRow: CGFloat = 334
            static let spotlightStep: CGFloat = 248
            static let messageRoom: CGFloat = 44
            static let categoryStep: CGFloat = 193
            static let pictureCorner: CGFloat = 12
            static let messageGap: CGFloat = 26
        }
    }

    enum Text {
        enum Phone {
            /// Page title.
            static let page = TextToken(size: 28, weight: .bold, line: 1.3, tracking: -0.02)
            /// Title of a full-page message.
            static let message = TextToken(size: 22, weight: .semibold, line: nil, tracking: 0)
            /// Title of a sheet, and of a message over the video.
            static let sheet = TextToken(size: 18, weight: .semibold, line: nil, tracking: 0)
            /// Channel name and the chosen page tab.
            static let name = TextToken(size: 17, weight: .semibold, line: 1.3, tracking: 0)
            /// A page tab that isn't chosen, and choices in a sheet.
            static let tab = TextToken(size: 17, weight: .medium, line: 1.3, tracking: 0)
            /// The filter button.
            static let filter = TextToken(size: 16, weight: .medium, line: nil, tracking: 0)
            /// Text of a full-page message.
            static let body = TextToken(size: 15, weight: .regular, line: nil, tracking: 0)
            /// Buttons.
            static let button = TextToken(size: 15, weight: .semibold, line: nil, tracking: 0)
            /// Stream title and category.
            static let detail = TextToken(size: 14, weight: .regular, line: 1.3, tracking: 0)
            /// Viewers, and notices.
            static let number = TextToken(size: 14, weight: .medium, line: 1.3, tracking: 0)
            /// Running time.
            static let time = TextToken(size: 13, weight: .medium, line: 1.3, tracking: 0)
            /// Bottom bar.
            static let bar = TextToken(size: 12, weight: .medium, line: 1.3, tracking: 0)
            /// Bottom bar, the current place.
            static let barChosen = TextToken(size: 12, weight: .semibold, line: 1.3, tracking: 0)
        }

        enum TV {
            /// Channel name in Spotlight.
            static let hero = TextToken(size: 44, weight: .bold, line: nil, tracking: 0)
            /// Page title.
            static let page = TextToken(size: 30, weight: .bold, line: 1.3, tracking: -0.02)
            /// Title of a message over the video.
            static let videoMessage = TextToken(size: 30, weight: .semibold, line: nil, tracking: 0)
            /// Title of a full-page message.
            static let message = TextToken(size: 28, weight: .semibold, line: nil, tracking: 0)
            /// Channel name while watching.
            static let watching = TextToken(size: 21, weight: .semibold, line: nil, tracking: 0)
            /// Stream title in Spotlight.
            static let heroTitle = TextToken(size: 19, weight: .regular, line: nil, tracking: 0)
            /// Title of a row.
            static let section = TextToken(size: 18, weight: .semibold, line: nil, tracking: 0)
            /// The menu on the left.
            static let menu = TextToken(size: 18, weight: .medium, line: nil, tracking: 0)
            /// Text of a full-page message.
            static let body = TextToken(size: 18, weight: .regular, line: nil, tracking: 0)
            /// Running time while watching.
            static let time = TextToken(size: 17, weight: .medium, line: nil, tracking: 0)
            /// Buttons.
            static let button = TextToken(size: 16, weight: .semibold, line: nil, tracking: 0)
            /// Category and viewers in Spotlight.
            static let heroDetail = TextToken(size: 16, weight: .regular, line: nil, tracking: 0)
            /// Channel name on a card.
            static let name = TextToken(size: 15, weight: .semibold, line: 1.3, tracking: 0)
            /// Filters, page tabs and notices.
            static let chip = TextToken(size: 15, weight: .medium, line: 1.3, tracking: 0)
            /// Stream title while watching.
            static let watchingTitle = TextToken(size: 15, weight: .regular, line: nil, tracking: 0)
            /// Category on a card.
            static let detail = TextToken(size: 13, weight: .regular, line: 1.3, tracking: 0)
            /// Viewers and running time on a picture.
            static let number = TextToken(size: 13, weight: .medium, line: 1.3, tracking: 0)
        }
    }
}
