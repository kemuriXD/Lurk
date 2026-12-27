import LurkShared
import Observation

/// Where the viewer is in the phone app, and what happens when they leave it and come back.
@MainActor
@Observable
final class PhoneModel {
    enum Tab {
        case following, browse
    }

    var tab = Tab.browse
    private(set) var isOpening = true
    private(set) var isAway = false
    let live: LiveModel
    /// Whether a stream plays. The watching screen says so.
    @ObservationIgnored var isPlaying: () -> Bool = { false }
    @ObservationIgnored private let now: () -> ContinuousClock.Instant
    @ObservationIgnored private var leftAt: ContinuousClock.Instant?

    init(live: LiveModel, now: @escaping () -> ContinuousClock.Instant = { .now }) {
        self.live = live
        self.now = now
    }

    /// The list is loaded and refreshed only while it can be seen.
    var followsList: Bool { tab == .browse && !isAway }

    func openingEnded() {
        isOpening = false
    }

    func wentAway() {
        isAway = true
        leftAt = now()
    }

    func cameBack() {
        isAway = false
        guard let leftAt else { return }
        self.leftAt = nil
        let away = (now() - leftAt).components.seconds * 1000
        guard Lurk.feature.common.startsFresh(awayMillis: away, playing: isPlaying()) else { return }
        tab = .browse
        live.isChoosingFilter = false
        live.toTop()
    }
}
