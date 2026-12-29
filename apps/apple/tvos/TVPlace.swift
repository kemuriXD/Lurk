import LurkShared

/// The places in the menu on the left.
enum TVPlace: CaseIterable, Hashable {
    case spotlight, following, browse, search, settings

    var name: String {
        switch self {
        case .spotlight: "Spotlight"
        case .following: "Following"
        case .browse: "Browse"
        case .search: "Search"
        case .settings: "Settings"
        }
    }

    var icon: IconName {
        switch self {
        case .spotlight: .star
        case .following: .heart
        case .browse: .grid
        case .search: .search
        case .settings: .sliders
        }
    }

    /// Whether its page exists. The focus skips the others.
    var isReady: Bool {
        switch self {
        case .spotlight, .following, .browse: true
        case .search: ComingLater.search.isReady
        case .settings: ComingLater.settings.isReady
        }
    }
}

/// Everything that can have the focus, outside of a stream.
enum TVSpot: Hashable {
    case menu(TVPlace)
    case liveChannels
    case filter(ChannelFilter)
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

    var isMenu: Bool { if case .menu = self { true } else { false } }
    var isCard: Bool { if case .card = self { true } else { false } }
}

/// What one press of Back does. Copied from the core once for each case: reading its enum again and again leaks.
enum TVBack: Hashable {
    case closeLayer, leaveStream, firstRow, toMenu, exit

    struct Situation: Hashable {
        var layerOpen = false
        var watching = false
        var onFirstRow = false
        var onMenu = false
    }

    @MainActor private static var known: [Situation: TVBack] = [:]

    @MainActor static func step(_ now: Situation) -> TVBack {
        if let step = known[now] { return step }
        let step = TVBack(
            Lurk.feature.common.tvBack(
                layerOpen: now.layerOpen, watching: now.watching, onFirstRow: now.onFirstRow, onRail: now.onMenu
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
