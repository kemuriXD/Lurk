import LurkShared
import Observation
import UIKit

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
    let watch: WatchModel
    let turning = Turning()
    /// Told the ways the screen may stand, each time they change.
    @ObservationIgnored var onTurn: (UIInterfaceOrientationMask) -> Void = { _ in }
    @ObservationIgnored private let now: () -> ContinuousClock.Instant
    @ObservationIgnored private var leftAt: ContinuousClock.Instant?

    init(live: LiveModel, watch: WatchModel, now: @escaping () -> ContinuousClock.Instant = { .now }) {
        self.live = live
        self.watch = watch
        self.now = now
        live.onWatch = { [turning] stream in
            turning.reset()
            watch.open(stream)
        }
    }

    /// The list is loaded and refreshed only while it can be seen.
    var followsList: Bool { tab == .browse && !isAway && !watch.isOpen }

    /// The ways the screen may stand.
    var orientations: UIInterfaceOrientationMask { watch.isOpen ? turning.orientations : .portrait }

    func openingEnded() {
        isOpening = false
    }

    func wentAway() {
        isAway = true
        leftAt = now()
        watch.wentAway()
    }

    func cameBack() {
        isAway = false
        startFreshAfterLong()
        watch.cameBack()
    }

    /// Before the stream is told that the app is back, so that one from hours ago isn't loaded only to be closed.
    private func startFreshAfterLong() {
        guard let leftAt else { return }
        self.leftAt = nil
        let away = (now() - leftAt).components.seconds * 1000
        guard Lurk.feature.common.startsFresh(awayMillis: away, playing: watch.isPlaying) else { return }
        watch.close()
        tab = .browse
        live.isChoosingFilter = false
        live.toTop()
    }
}
