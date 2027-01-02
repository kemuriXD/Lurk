import UIKit

/// How chat is drawn: what the viewer has chosen, and what the device gives. Rows are laid out again when it changes.
struct ChatLook: Equatable {
    /// The steps of the sizes in the core, the usual one in the middle.
    enum Size: String, CaseIterable {
        case smallest = "SMALLEST"
        case small = "SMALL"
        case normal = "NORMAL"
        case large = "LARGE"
        case largest = "LARGEST"

        var factor: CGFloat {
            switch self {
            case .smallest: 0.8125
            case .small: 0.90625
            case .normal: 1
            case .large: 1.15625
            case .largest: 1.3125
            }
        }
    }

    var text = Size.normal
    var emotes = Size.normal
    var showsTimes = false
    /// Not where everything is from one person.
    var showsNames = true
    var blursSensitive = true
    var blursUnlisted = false
    var isLight = false
    /// Chat always is on a TV. What lies under a card has to be stronger then.
    var isOverVideo = ChatLook.isOnTV
    /// How much larger the viewer has the text of every app.
    var system: CGFloat = 1
    /// For an emote that is shown by itself.
    var zoom: CGFloat = 1
    /// Pixels to a point.
    var scale: CGFloat = 3
    var locale = Locale.current
    var timeZone = TimeZone.current
    /// Emotes the viewer has asked to see, by their `id`.
    var revealed: Set<String> = []

    /// Apple TV draws on twice as many points as the measures are written for, and its rows stand a little closer.
    #if os(tvOS)
        private static let isOnTV = true
        static let unit: CGFloat = 2
        static let gap: CGFloat = 14
    #else
        private static let isOnTV = false
        static let unit: CGFloat = 1
        static let gap: CGFloat = 15
    #endif
}

extension CGFloat {
    /// A measure of a drawing of chat in points.
    var inChat: CGFloat { self * ChatLook.unit }
}

/// The fonts, colours and measures of a look, made once for all rows. `width` is that of a row.
final class ChatTools {
    let look: ChatLook
    let width: CGFloat
    let colours: ChatColours
    let text: UIFont
    let name: UIFont
    /// The line above a message that says what happened.
    let head: UIFont
    let line: UIFont
    let quote: UIFont
    let time: UIFont
    /// How much larger than usual an emote is.
    let emote: CGFloat
    let badge: CGFloat

    let gap = ChatLook.gap * ChatLook.unit
    let betweenLines = 2 * ChatLook.unit
    let cardPad = 12 * ChatLook.unit
    let cardGap = 8 * ChatLook.unit
    let headIcon: CGFloat
    let lineIcon: CGFloat
    let quoteIcon: CGFloat
    let iconGap = 8 * ChatLook.unit
    let quoteIconGap = 6 * ChatLook.unit
    let underQuote = 3 * ChatLook.unit
    let boxPad = 5 * ChatLook.unit
    let boxCorner = 6 * ChatLook.unit
    private let times = DateFormatter()

    init(_ look: ChatLook, width: CGFloat) {
        self.look = look
        self.width = width
        colours = look.isLight ? .light : .dark
        let grown = look.text.factor * look.system * ChatLook.unit
        func font(_ size: CGFloat, _ weight: String) -> UIFont {
            UIFont(name: "Geist-\(weight)", size: size) ?? .systemFont(ofSize: size)
        }
        let usual: CGFloat = 16
        text = font(usual * grown, "Regular")
        name = font(usual * grown, "SemiBold")
        head = font((usual - 2) * grown, "SemiBold")
        line = font((usual - 2) * grown, "Regular")
        quote = font((usual - 3) * grown, "Regular")
        time = font((usual - 3) * grown, "Regular")
        emote = look.emotes.factor * min(look.system, 2) * ChatLook.unit * look.zoom
        badge = (17 * grown).rounded()
        headIcon = (18 * grown).rounded()
        lineIcon = (16 * grown).rounded()
        quoteIcon = (14 * grown).rounded()
        times.locale = look.locale
        times.timeZone = look.timeZone
        times.setLocalizedDateFormatFromTemplate("jmm")
    }

    func clock(_ date: Date) -> String { times.string(from: date) }
}
