import CoreGraphics
import LurkShared

/// What the viewer has chosen for how chat looks and where it is, copied from the core once for each change. No enum
/// of the core crosses over (KT-92451).
struct ChatChoices: Equatable {
    /// Where chat is on a phone that lies sideways. The names are those of the core's `SidewaysChat`.
    enum Sideways: String, CaseIterable {
        case beside = "BESIDE"
        case over = "OVER"
        case hidden = "HIDDEN"
    }

    /// Where the box is on a TV. The names are those of the core's `ChatPlace`.
    enum Place: String, CaseIterable {
        case right = "RIGHT"
        case left = "LEFT"
        case topRight = "TOP_RIGHT"
        case bottomRight = "BOTTOM_RIGHT"
        case topLeft = "TOP_LEFT"
        case bottomLeft = "BOTTOM_LEFT"
        /// Wide, along the bottom.
        case bottom = "BOTTOM"
        /// Where the viewer has put it.
        case free = "FREE"
    }

    /// The names are those of the core's `ChatWidth`.
    enum Width: String, CaseIterable {
        case narrow = "NARROW"
        case medium = "MEDIUM"
        case wide = "WIDE"
    }

    var text = ChatLook.Size.normal
    var emotes = ChatLook.Size.normal
    var showsTimes = false
    var blursSensitive = true
    var blursUnlisted = false
    /// How solid the layer between chat and a video is, in percent.
    var background = 70
    var isFrosted = true
    var sideways = Sideways.beside
    /// In points, or nil while nobody has dragged it.
    var sidewaysWidth: Int?
    var place = Place.right
    /// Where the viewer has put the box: from 0 to 1 of the room it can move in.
    var spot = CGPoint(x: 1, y: 0)
    /// On a TV: at the side of the page and as high as that, not in a box.
    var isDocked = false
    /// Chat that is docked leaves the picture as large as it is, and lies over it.
    var isDockedOver = false
    /// How high the box is.
    var messages = 10
    var width = Width.medium
    var dockedWidth = Width.medium
    /// What stands out.
    var highlights: Set<ChatSwitch> = []

    init() {}

    init(_ settings: Lurk.core.model.ChatSettings) {
        text = ChatLook.Size(rawValue: apple.textSizeOf(settings: settings)) ?? .normal
        emotes = ChatLook.Size(rawValue: apple.emoteSizeOf(settings: settings)) ?? .normal
        showsTimes = settings.showTimes
        blursSensitive = settings.blurSensitive
        blursUnlisted = settings.blurUnlisted
        background = Int(settings.background)
        isFrosted = settings.frosted
        sideways = Sideways(rawValue: apple.sidewaysOf(settings: settings)) ?? .beside
        sidewaysWidth = settings.sidewaysWidth.map(Int.init)
        place = Place(rawValue: apple.placeOf(settings: settings)) ?? .right
        spot = CGPoint(x: CGFloat(settings.spot.x), y: CGFloat(settings.spot.y))
        isDocked = settings.docked
        isDockedOver = settings.dockedOver
        messages = Int(settings.messages)
        width = Width(rawValue: apple.widthOf(settings: settings)) ?? .medium
        dockedWidth = Width(rawValue: apple.dockedWidthOf(settings: settings)) ?? .medium
        highlights = Set(apple.highlightsOf(settings: settings).compactMap(ChatSwitch.init))
    }
}

/// One choice that the viewer makes anew. The core keeps it, and tells of it in the next `ChatChoices`.
enum ChatChoice: Equatable {
    case text(ChatLook.Size)
    case emotes(ChatLook.Size)
    case times(Bool)
    /// In percent.
    case background(Int)
    case highlight(ChatSwitch, Bool)
    case sideways(ChatChoices.Sideways)
    case sidewaysWidth(Int)
    case frosted(Bool)
    /// Chat is in a box again with each of these two.
    case place(ChatChoices.Place)
    case spot(CGPoint)
    case docked
    case dockedOver(Bool)
    case messages(Int)
    case width(ChatChoices.Width)
    case dockedWidth(ChatChoices.Width)

    var intent: any Lurk.feature.chat.ChatSettingsIntent {
        typealias Intent = Lurk.feature.chat.ChatSettingsIntent
        return switch self {
        case let .text(size): apple.chooseTextSize(name: size.rawValue)
        case let .emotes(size): apple.chooseEmoteSize(name: size.rawValue)
        case let .times(isOn): Intent.ShowTimes(on: isOn)
        case let .background(percent): Intent.SetBackground(percent: Int32(percent))
        case let .highlight(highlight, isOn): apple.turnHighlight(name: highlight.rawValue, on: isOn)
        case .sideways(.beside): Intent.SetSideways(chat: .BESIDE)
        case .sideways(.over): Intent.SetSideways(chat: .OVER)
        case .sideways(.hidden): Intent.SetSideways(chat: .HIDDEN)
        case let .sidewaysWidth(width): Intent.SetSidewaysWidth(width: Int32(width))
        case let .frosted(isOn): Intent.SetFrosted(on: isOn)
        case let .place(place): apple.choosePlace(name: place.rawValue)
        case let .spot(spot): Intent.PutAt(spot: Lurk.core.model.ChatSpot(x: Float(spot.x), y: Float(spot.y)))
        case .docked: Intent.SetDocked(on: true)
        case let .dockedOver(isOn): Intent.SetDockedOver(on: isOn)
        case let .messages(count): Intent.SetMessages(count: Int32(count))
        case let .width(width): apple.chooseWidth(name: width.rawValue)
        case let .dockedWidth(width): apple.chooseDockedWidth(name: width.rawValue)
        }
    }
}

extension ChatLook.Size {
    var label: String { rawValue.prefix(1) + rawValue.dropFirst().lowercased() }
}
