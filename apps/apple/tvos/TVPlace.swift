import LurkShared

/// The places in the menu. Those whose page comes later are not in it yet: the system's menu can't show them as such.
enum TVPlace: CaseIterable, Hashable {
    case spotlight, following, browse

    var name: String {
        switch self {
        case .spotlight: "Spotlight"
        case .following: "Following"
        case .browse: "Browse"
        }
    }

    var icon: IconName {
        switch self {
        case .spotlight: .star
        case .following: .heart
        case .browse: .grid
        }
    }
}

/// Everything on the pages that can have the focus. The system's menu has it to itself.
enum TVSpot: Hashable {
    /// The button that stands for the menu until it is opened for the first time.
    case menuButton
    case liveChannels
    case filter
    /// The button of the message about a service.
    case tryAgain
    case card(String)
    /// The big channel's button in Spotlight.
    case watch
    /// A channel in a row of Spotlight. nil: the row itself, while it is on its way.
    case inRow(String, String?)
    /// The page while its list is on the way. Nothing shows that it has the focus.
    case loading
    /// The button of a message that stands instead of a list.
    case answer
    /// "Browse live channels" on Following.
    case browse

    var isCard: Bool { if case .card = self { true } else { false } }
}

/// What one press of Back does. From every row it leads to the menu, as in the system's own apps. Copied from the core
/// once for each case: reading its enum again and again leaks.
enum TVBack: Hashable {
    case closeLayer, leaveStream, firstRow, toMenu, exit

    struct Situation: Hashable {
        var layerOpen = false
        var watching = false
        var onMenu = false
    }

    @MainActor private static var known: [Situation: TVBack] = [:]

    @MainActor static func step(_ now: Situation) -> TVBack {
        if let step = known[now] { return step }
        let step = TVBack(
            Lurk.feature.common.tvBack(
                layerOpen: now.layerOpen, watching: now.watching, onFirstRow: true, onRail: now.onMenu
            )
        )
        known[now] = step
        return step
    }

    private init(_ step: Lurk.feature.common.TvBackStep) {
        switch step {
        case .CLOSE_LAYER: self = .closeLayer
        case .LEAVE_STREAM: self = .leaveStream
        case .FIRST_ROW: self = .firstRow
        case .TO_RAIL: self = .toMenu
        default: self = .exit
        }
    }
}
