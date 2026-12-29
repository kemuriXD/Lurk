import LurkShared

/// Controls whose page comes later. They are drawn in their place, dimmed, and can't be pressed.
enum ComingLater: CaseIterable {
    case signIn, categories, search, follow, chat, playerMenu, pip, channelPage, settings

    /// Read from the core once, however often a view asks.
    private static let ready: Set<ComingLater> = Set(
        allCases.filter { Lurk.feature.common.Features.shared.ready(feature: $0.feature) }
    )

    var isReady: Bool { Self.ready.contains(self) }

    private var feature: Lurk.feature.common.Feature {
        switch self {
        case .signIn: .SIGN_IN
        case .categories: .CATEGORIES
        case .search: .SEARCH
        case .follow: .FOLLOW
        case .chat: .CHAT
        case .playerMenu: .PLAYER_MENU
        case .pip: .PIP
        case .channelPage: .CHANNEL_PAGE
        case .settings: .SETTINGS
        }
    }
}
