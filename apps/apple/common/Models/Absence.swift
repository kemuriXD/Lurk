import LurkShared

/// How long the viewer has been away from the app, and whether that was long enough to start afresh.
struct Absence {
    private var since: ContinuousClock.Instant?

    mutating func began(at time: ContinuousClock.Instant) {
        since = time
    }

    /// Whether the app opens as new, now that the viewer is back. Never while something plays.
    mutating func ended(at time: ContinuousClock.Instant, playing: Bool) -> Bool {
        guard let since else { return false }
        self.since = nil
        let away = (time - since).components.seconds * 1000
        return Lurk.feature.common.startsFresh(awayMillis: away, playing: playing)
    }
}
