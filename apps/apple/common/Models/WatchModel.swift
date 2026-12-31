import LurkShared
import Observation

/// The stream that is watched and what the viewer does with it. Views read `snapshot`, which is copied once for each
/// state and changes only when something on the page does.
@MainActor
@Observable
final class WatchModel {
    /// nil while no stream is open. Views are told once it is in place, as in `LiveModel`.
    private(set) var snapshot: WatchSnapshot? {
        get {
            access(keyPath: \.snapshot)
            return current
        }
        set {
            current = newValue
            withMutation(keyPath: \.snapshot) {}
        }
    }
    @ObservationIgnored private var current: WatchSnapshot?
    /// A picture has been on screen since it was opened or loaded again.
    private(set) var hasPlayed = false
    private(set) var isAway = false
    /// The stream that was closed last, as it stood then.
    @ObservationIgnored private(set) var left: WatchSnapshot?
    /// Whether that one was on screen with a picture of the video.
    @ObservationIgnored private(set) var leftVideo = false
    /// Shows the picture. A page only places its `PlayerSurface`.
    @ObservationIgnored let player: LurkPlayer
    /// Told when the stream is closed, whoever closed it.
    @ObservationIgnored var onClose: () -> Void = {}
    @ObservationIgnored private let feed: any WatchFeed
    /// The core has taken the open stream over.
    @ObservationIgnored private var isTaken = false

    init(feed: any WatchFeed, player: LurkPlayer) {
        self.feed = feed
        self.player = player
    }

    var isOpen: Bool { snapshot != nil }

    /// The core looks after a channel's details only meanwhile.
    var isFollowed: Bool { isOpen && !isAway }

    /// Whether a stream plays or is on its way, by what the core says at this moment.
    var isPlaying: Bool {
        guard isOpen, feed.current.stream != nil else { return false }
        let stage = WatchStage(feed.current.view)
        return stage != .paused && !stage.isOver
    }

    /// Takes in every state until cancelled.
    func follow() async {
        await feed.follow { take($0) }
    }

    func open(_ stream: Lurk.core.model.Stream) {
        show(stream)
        feed.send(Lurk.feature.player.WatchIntent.Open(stream: stream))
    }

    /// Opens one of `snapshot.others` in place of the stream that is open.
    func switchTo(_ id: String) {
        guard let stream = feed.current.switchTo.first(where: { Lurk.feature.common.getKey($0) == id }) else { return }
        show(stream)
        feed.send(Lurk.feature.player.WatchIntent.SwitchTo(stream: stream))
    }

    /// Leaves the stream. It stops, also when it was still starting.
    func close() {
        guard isOpen else { return }
        left = snapshot
        leftVideo = hasPlayed && left?.stage.isOver == false
        snapshot = nil
        feed.send(Lurk.feature.player.WatchIntent.Close.shared)
        onClose()
    }

    func tap() { feed.send(Lurk.feature.player.WatchIntent.Tap.shared) }
    /// Shows the controls, or keeps them longer.
    func press() { feed.send(Lurk.feature.player.WatchIntent.Press.shared) }
    func showSwitch(_ isOn: Bool) { feed.send(Lurk.feature.player.WatchIntent.ShowSwitch(on: isOn)) }
    func playPause() { feed.send(Lurk.feature.player.WatchIntent.PlayPause.shared) }
    func backToLive() { feed.send(Lurk.feature.player.WatchIntent.BackToLive.shared) }
    func reload() { feed.send(Lurk.feature.player.WatchIntent.Reload.shared) }
    func tryAgain() { feed.send(Lurk.feature.player.WatchIntent.TryAgain.shared) }

    /// The app itself is off the screen, not just turned or behind a dialog. The core pauses the stream.
    func wentAway() {
        guard !isAway else { return }
        isAway = true
        feed.send(Lurk.feature.player.WatchIntent.AppLeft.shared)
    }

    /// The core goes back to live. What played before plays on after a short time away and stays paused after a longer
    /// one. The system doesn't say whether the device slept meanwhile, so only the time counts here.
    func cameBack() {
        guard isAway else { return }
        isAway = false
        feed.send(Lurk.feature.player.WatchIntent.AppReturned.shared)
    }

    private func show(_ stream: Lurk.core.model.Stream) {
        isTaken = false
        hasPlayed = false
        player.willChange()
        snapshot = WatchSnapshot(opening: stream)
    }

    private func take(_ state: Lurk.feature.player.WatchUiState) {
        guard let open = snapshot?.channel.id else { return }
        guard let stream = state.stream else {
            // Before the core has taken the stream over, this is still about the time before it.
            if isTaken { close() }
            return
        }
        let next = WatchSnapshot(state, of: stream)
        guard next.channel.id == open else { return }
        isTaken = true
        let played = next.stage == .playing || (hasPlayed && next.stage != .starting)
        if played != hasPlayed { hasPlayed = played }
        if next != snapshot { snapshot = next }
    }
}
