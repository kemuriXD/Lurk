#if DEBUG
    import LurkShared

    /// The choices for chat as the core keeps them, for a chat that nobody wrote.
    struct SampleChoices {
        typealias Intent = Lurk.feature.chat.ChatSettingsIntent
        typealias Model = Lurk.core.model

        var text = Model.ChatSize.NORMAL
        var emotes = Model.ChatSize.NORMAL
        var showsTimes = false
        var background: Int32 = 70
        var isFrosted = true
        var sideways = Model.SidewaysChat.BESIDE
        var sidewaysWidth: Int32?
        var place = Model.ChatPlace.RIGHT
        var spot = Model.ChatSpot(x: 1, y: 0)
        var isDocked = false
        var isDockedOver = false
        var messages: Int32 = 10
        var width = Model.ChatWidth.MEDIUM
        var dockedWidth = Model.ChatWidth.MEDIUM
        /// By their names.
        var highlights: [String: Bool] = [:]

        var settings: Model.ChatSettings {
            Model.ChatSettings(
                textSize: text, emoteSize: emotes, showTimes: showsTimes, blurSensitive: true, blurUnlisted: false,
                background: background, frosted: isFrosted, place: place, spot: spot,
                docked: isDocked, dockedOver: isDockedOver, messages: messages, width: width, dockedWidth: dockedWidth,
                sideways: sideways,
                sidewaysWidth: sidewaysWidth, highlights: highlights)
        }

        /// Whether it was about one of these.
        mutating func take(_ intent: any Lurk.feature.chat.ChatIntent) -> Bool {
            if takePlace(intent) { return true }
            switch intent {
            case let change as Intent.SetTextSize: text = change.size
            case let change as Intent.SetEmoteSize: emotes = change.size
            case let change as Intent.ShowTimes: showsTimes = change.on
            case let change as Intent.SetBackground: background = change.percent
            case let change as Intent.SetFrosted: isFrosted = change.on
            case let change as Intent.SetSideways: sideways = change.chat
            case let change as Intent.SetSidewaysWidth: sidewaysWidth = change.width
            case let change as Intent.SetHighlight: highlights[String(describing: change.highlight)] = change.on
            default: return false
            }
            return true
        }

        /// Where chat is on a TV.
        private mutating func takePlace(_ intent: any Lurk.feature.chat.ChatIntent) -> Bool {
            switch intent {
            case let change as Intent.SetPlace:
                place = change.place
                isDocked = false
            case let change as Intent.PutAt:
                place = .FREE
                spot = change.spot
                isDocked = false
            case let change as Intent.SetDocked: isDocked = change.on
            case let change as Intent.SetDockedOver: isDockedOver = change.on
            case let change as Intent.SetMessages: messages = change.count
            case let change as Intent.SetWidth: width = change.width
            case let change as Intent.SetDockedWidth: dockedWidth = change.width
            default: return false
            }
            return true
        }
    }
#endif
