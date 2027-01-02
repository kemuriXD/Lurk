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
        }
    }
}
