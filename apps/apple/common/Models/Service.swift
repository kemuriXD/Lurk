import LurkShared

/// A service as views draw it, so that drawing never reads the core's own.
enum Service: Equatable, Sendable {
    case twitch, kick

    init(_ platform: Lurk.core.model.Platform) {
        self = platform == .KICK ? .kick : .twitch
    }

    var name: String { self == .twitch ? "Twitch" : "Kick" }

    var platform: Lurk.core.model.Platform { self == .twitch ? .TWITCH : .KICK }
}

/// Which services a list shows.
enum ChannelFilter: CaseIterable, Equatable, Sendable {
    case all, twitch, kick

    init(_ filter: Lurk.feature.common.PlatformFilter) {
        switch filter {
        case .TWITCH: self = .twitch
        case .KICK: self = .kick
        default: self = .all
        }
    }

    var filter: Lurk.feature.common.PlatformFilter {
        switch self {
        case .all: .ALL
        case .twitch: .TWITCH
        case .kick: .KICK
        }
    }

    /// The one service shown, or nil for both.
    var service: Service? {
        switch self {
        case .all: nil
        case .twitch: .twitch
        case .kick: .kick
        }
    }

    /// What the button says, and with both services spelled out what the sheet says.
    var shortName: String { service?.name ?? "All" }
    var longName: String { service?.name ?? "Twitch and Kick" }
}
