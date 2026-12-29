import Foundation
import LurkShared

/// What the picture is doing.
enum WatchStage: Equatable, Sendable {
    /// Nothing has been on screen yet, or it was asked to load again.
    case starting
    case playing
    case paused
    case reconnecting
    case wontPlay
    case ended

    init(_ view: Lurk.feature.player.WatchView) {
        switch view {
        case .PLAYING: self = .playing
        case .PAUSED: self = .paused
        case .RECONNECTING: self = .reconnecting
        case .WONT_PLAY: self = .wontPlay
        case .ENDED: self = .ended
        default: self = .starting
        }
    }

    /// Whether the controls of a picture lie over it, and not a message.
    var hasControls: Bool { self == .playing || self == .paused }

    /// There is no picture now, and none comes unless the viewer asks.
    var isOver: Bool { self == .wontPlay || self == .ended }
}

/// The channel on screen, copied from the core once for each state.
struct WatchedChannel: Equatable, Sendable {
    let id: String
    let name: String
    let title: String
    let viewers: String
    let service: Service
    let startedAt: Date?
    let avatar: URL?
    /// The picture that the list showed of it.
    let preview: URL?
    /// What VoiceOver says for the name, viewers and title together.
    let spoken: String
    /// The same without the viewers, for when nobody is watching any more.
    let spokenWhenOver: String

    init(_ stream: Lurk.core.model.Stream) {
        id = Lurk.feature.common.getKey(stream)
        name = stream.displayName
        title = stream.title
        viewers = Lurk.feature.common.formatViewers(count: stream.viewers)
        service = Service(stream.channel.platform)
        startedAt = stream.startedAt.map {
            Date(timeIntervalSince1970: Double($0.toEpochMilliseconds()) / 1000)
        }
        avatar = stream.avatarUrl.flatMap { $0.isEmpty ? nil : URL(string: $0) }
        preview = stream.thumbnailUrl.flatMap { $0.isEmpty ? nil : URL(string: $0) }
        let count = Lurk.feature.common.spokenViewers(count: stream.viewers)
        spoken = Self.sentence([name, service.name, count, title])
        spokenWhenOver = Self.sentence([name, service.name, title])
    }

    private static func sentence(_ parts: [String]) -> String {
        parts.filter { !$0.isEmpty }.joined(separator: ", ")
    }
}

/// Another channel that can be watched instead.
struct OtherChannel: Identifiable, Equatable, Sendable {
    let id: String
    let name: String
    let category: String?
    let avatar: URL?
    /// What VoiceOver says for it.
    let spoken: String

    init(_ stream: Lurk.core.model.Stream) {
        id = Lurk.feature.common.getKey(stream)
        name = stream.displayName
        category = stream.category.flatMap { $0.name.isEmpty ? nil : $0.name }
        avatar = stream.avatarUrl.flatMap { $0.isEmpty ? nil : URL(string: $0) }
        spoken = [name, Service(stream.channel.platform).name, category].compactMap { $0 }.joined(separator: ", ")
    }
}

/// One state of the watching screen in Swift's own values.
struct WatchSnapshot: Equatable, Sendable {
    var channel: WatchedChannel
    var stage = WatchStage.starting
    /// The picture waits for more of the stream.
    var isBuffering = false
    var hasControlsUp = true
    /// Whether the dot beside the running time is red.
    var isLive = true
    /// Paused, or too far behind.
    var offersLive = false
    /// The viewer has asked for other channels, which stand in the place of the controls. Only the TV app does.
    var isSwitching = false
    /// The channels to switch to. Empty while they are on their way, and while nobody has asked and the stream isn't
    /// over.
    var others: [OtherChannel] = []

    /// As it stands from the tap on a channel until the core has something to say.
    init(opening stream: Lurk.core.model.Stream) {
        channel = WatchedChannel(stream)
    }

    init(_ state: Lurk.feature.player.WatchUiState, of stream: Lurk.core.model.Stream) {
        channel = WatchedChannel(stream)
        stage = WatchStage(state.view)
        isBuffering = state.buffering
        hasControlsUp = state.controls
        isLive = state.live
        offersLive = state.backToLive
        isSwitching = state.switching
        others = state.switchTo.map(OtherChannel.init)
    }
}
