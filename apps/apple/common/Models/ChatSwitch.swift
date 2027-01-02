import LurkShared

/// What can stand out in a chat or not. The names are those of the core's `ChatHighlight`, in the same order.
enum ChatSwitch: String, CaseIterable {
    case yourName = "YOUR_NAME"
    case subsAndGifts = "SUBS_AND_GIFTS"
    case pinnedMessages = "PINNED_MESSAGES"
    case pollsAndPredictions = "POLLS_AND_PREDICTIONS"
    case bits = "BITS"
    case announcements = "ANNOUNCEMENTS"
    case raids = "RAIDS"
    case hypeTrains = "HYPE_TRAINS"
    case sharedChat = "SHARED_CHAT"
    case charityDonations = "CHARITY_DONATIONS"
    case watchStreaks = "WATCH_STREAKS"
    case highlightedMessages = "HIGHLIGHTED_MESSAGES"
    case firstMessages = "FIRST_MESSAGES"
    case powerUps = "POWER_UPS"
    case modAnniversaries = "MOD_ANNIVERSARIES"
    case kicks = "KICKS"
    case hosts = "HOSTS"
    case chatMoving = "CHAT_MOVING"
    case rewards = "REWARDS"

    /// nil for those that both services have.
    var service: Service? {
        switch self {
        case .yourName, .subsAndGifts, .pinnedMessages, .pollsAndPredictions: nil
        case .kicks, .hosts, .chatMoving, .rewards: .kick
        default: .twitch
        }
    }

    static let everywhere = allCases.filter { $0.service == nil }
    static func only(on service: Service) -> [ChatSwitch] { allCases.filter { $0.service == service } }

    var label: String {
        switch self {
        case .hypeTrains: "Hype Trains"
        case .powerUps: "Power-ups"
        case .chatMoving: "Chat moving channel"
        default:
            rawValue.prefix(1) + rawValue.dropFirst().lowercased().replacingOccurrences(of: "_", with: " ")
        }
    }

    /// In the middle of a sentence. These two are names.
    var inSentence: String {
        [.hypeTrains, .kicks].contains(self) ? label : label.prefix(1).lowercased() + label.dropFirst()
    }

    /// It only makes somebody's own message stand out. The others say that something has happened.
    var isOfAPerson: Bool { [.yourName, .firstMessages, .highlightedMessages, .powerUps].contains(self) }

    var icon: IconName {
        switch self {
        case .yourName: .at
        case .subsAndGifts: .gift
        case .pinnedMessages: .pin
        case .pollsAndPredictions: .poll
        case .bits: .bits
        case .announcements: .announcement
        case .raids, .hosts: .raid
        case .hypeTrains: .train
        case .sharedChat: .people
        case .charityDonations: .heart
        case .watchStreaks: .flame
        case .highlightedMessages, .rewards: .star
        case .firstMessages: .spark
        case .powerUps: .bolt
        case .modAnniversaries: .shield
        case .kicks: .kicks
        case .chatMoving: .move
        }
    }
}

extension ChatRowModel {
    /// What turns off rows like this one. nil when nothing does.
    var highlight: ChatSwitch? { apple.switchOf(row: row).flatMap(ChatSwitch.init) }
}
