import AVFoundation
import LurkShared

/// One load: an item with a player, a layer and a loader of its own, so that it can get ready behind the picture of the
/// load before it. It only watches AVPlayer. What follows from that is decided by `LurkPlayer`.
@MainActor
final class LoadedStream {
    let id: Int32
    let player: AVPlayer
    let item: AVPlayerItem
    let layer: AVPlayerLayer
    let loader: PlaylistLoader

    /// Play or pause has been asked for, so a pause from now on is a real one. AVPlayer also starts out paused.
    private(set) var isStarted = false
    private(set) var hasEnded = false
    /// It has ended or failed and takes no more orders.
    var isOver = false
    /// The state the core was told last.
    var reported: apple.ApplePlayerState?

    /// There is a picture of it. After the network has gone the layer says no, though the last one is still on screen.
    var hasPicture: Bool { hadPicture || layer.isReadyForDisplay }
    private var hadPicture = false

    /// AVPlayer gave up on the way, which its item's status doesn't show.
    private var hasBrokenOff = false
    private var breakOffError: NSError?
    private var seeks = 0
    /// Told to play from a standstill while a jump runs. It starts once that is there: until then the picture would
    /// move, and be heard, where it was.
    private var waitsForJump = false
    private var standsStill = false
    private var ownOffset: CMTime?
    /// A distance from live that waits until the picture moves again. The inner nil: AVPlayer's own.
    private var waitingDistance: Double??
    private var watches: [NSKeyValueObservation] = []
    private var notices: [any NSObjectProtocol] = []
    private var clock: Any?

    init(id: Int32, url: URL, behindLive: Double?, fetch: @escaping PlaylistLoader.Fetch) {
        self.id = id
        loader = PlaylistLoader(fetch: fetch)
        let asset = AVURLAsset(url: url)
        asset.resourceLoader.setDelegate(loader, queue: loader.queue)
        item = AVPlayerItem(asset: asset)
        player = AVPlayer()
        // By default AVPlayer pauses at the end, which looks as if the system had paused it.
        player.actionAtItemEnd = .none
        layer = AVPlayerLayer(player: player)
        setBehindLive(behindLive)
    }

    /// Calls back on the main thread, a moment after something has changed. By then more may have, so whoever is called
    /// looks at how things are and not at what happened.
    func start(
        onChange: @escaping @MainActor (LoadedStream) -> Void,
        onStall: @escaping @MainActor (LoadedStream) -> Void,
        onTick: @escaping @MainActor (LoadedStream) -> Void
    ) {
        let changed: @Sendable () -> Void = { [weak self] in
            DispatchQueue.main.async {
                guard let self else { return }
                self.hadPicture = self.hasPicture
                onChange(self)
            }
        }
        watches = [
            player.observe(\.timeControlStatus) { _, _ in changed() },
            item.observe(\.status) { _, _ in changed() },
            layer.observe(\.isReadyForDisplay) { _, _ in changed() },
        ]
        watch(AVPlayerItem.playbackStalledNotification) { stream, _ in onStall(stream) }
        watch(AVPlayerItem.didPlayToEndTimeNotification) { stream, _ in
            stream.hasEnded = true
            onChange(stream)
        }
        watch(AVPlayerItem.failedToPlayToEndTimeNotification) { stream, error in
            stream.hasBrokenOff = true
            stream.breakOffError = error
            onChange(stream)
        }
        let ticked: @Sendable (CMTime) -> Void = { [weak self] _ in
            MainActor.assumeIsolated { self.map(onTick) }
        }
        let second = CMTime(value: 1, timescale: 1)
        clock = player.addPeriodicTimeObserver(forInterval: second, queue: .main, using: ticked)
        player.replaceCurrentItem(with: item)
    }

    /// Its picture stays until the load after it has one. If it was paused as that one was told to play, it is `still`:
    /// another play is not for it.
    func kept(still: Bool) -> LoadedStream {
        standsStill = still || waitsForJump
        waitsForJump = false
        return self
    }

    func play() {
        guard !standsStill else { return }
        isStarted = true
        if seeks > 0, player.timeControlStatus == .paused { waitsForJump = true } else { player.play() }
    }

    func pause() {
        isStarted = true
        waitsForJump = false
        player.pause()
    }

    /// What it is doing. On the way to where it is to play it waits, though AVPlayer calls that paused.
    var status: AVPlayer.TimeControlStatus { waitsForJump ? .waitingToPlayAtSpecifiedRate : player.timeControlStatus }

    /// There is something to look at, or nobody wants it to move yet and it has loaded.
    func isReady(playing: Bool) -> Bool {
        item.status == .readyToPlay && layer.isReadyForDisplay && (!playing || player.timeControlStatus == .playing)
    }

    /// Why it can't go on, or nil.
    var failure: Failure? {
        guard item.status == .failed || hasBrokenOff else { return nil }
        return Failure((item.error ?? player.error).map { $0 as NSError } ?? breakOffError, playlist: loader.hasFailed)
    }

    /// The program date on screen. There is none while a jump runs: the picture is still the one from before.
    var dateOnScreen: Date? { seeks == 0 ? item.currentDate() : nil }

    /// To `place`, or without one to live. `refused` if AVPlayer doesn't get there. It does that after a long pause,
    /// and then with every jump.
    func seekToLive(place: CMTime? = nil, refused: @escaping @MainActor () -> Void) {
        // AVFoundation ends the app over a seek before the item is ready. It starts at live anyway.
        guard item.status == .readyToPlay else { return }
        // It jumps anyway, and then to the distance asked for last.
        if let distance = waitingDistance { setDistance(distance) }
        seeks += 1
        let isThere: @Sendable (Bool) -> Void = { [weak self] isThere in
            DispatchQueue.main.async {
                guard let self else { return }
                self.seeks -= 1
                // One that a newer jump has replaced isn't there either.
                guard self.seeks == 0 else { return }
                guard isThere else { return refused() }
                if self.waitsForJump {
                    self.waitsForJump = false
                    self.player.play()
                }
            }
        }
        if let place {
            item.seek(to: place, toleranceBefore: .zero, toleranceAfter: .zero, completionHandler: isThere)
        } else {
            item.seek(to: .positiveInfinity, completionHandler: isThere)
        }
    }

    /// From the jump until the picture moves, as measured.
    private static let gettingGoing = 0.2

    /// Where the picture is `seconds` behind live by the dates of the stream, or nil if that can't be told or played.
    func place(behindLive seconds: Double, now: Date) -> CMTime? {
        guard let date = item.currentDate() else { return nil }
        guard let end = item.seekableTimeRanges.last?.timeRangeValue.end else { return nil }
        let ahead = now.timeIntervalSince(date) - seconds + Self.gettingGoing
        let place = item.currentTime() + CMTime(seconds: ahead, preferredTimescale: 600)
        // That end is where AVPlayer itself would play. The stream goes on for as long as it keeps away from live.
        return place.isNumeric && place < end + item.configuredTimeOffsetFromLive ? place : nil
    }

    /// Counts for the start and for every jump to live after this.
    ///
    /// Not while AVPlayer has nothing to play: it would jump back to that distance, into what it has shown already,
    /// and the systems before 27 lose track of it there. They say that it plays with nothing left to show, and stay
    /// that way when the network is back. A stall adds to the distance by itself.
    ///
    /// Nor while it is closer to live than that, as when a channel gets going again bit by bit: it would go back for it
    /// just the same, and some seconds would be shown twice. If it never gets that far behind, the next jump takes it.
    func setBehindLive(_ seconds: Double?) {
        waitingDistance = .some(seconds)
        catchUpWithDistance()
    }

    /// To be called as time goes on.
    func catchUpWithDistance() {
        if let distance = waitingDistance, !isStuck, isBehindLive(distance) { setDistance(distance) }
    }

    /// Whether it plays at least that far behind live. Where nothing moves, there is no place to lose.
    private func isBehindLive(_ distance: Double?) -> Bool {
        guard item.status == .readyToPlay, player.timeControlStatus != .paused else { return true }
        guard let wanted = distance ?? ownOffset?.seconds else { return true }
        // The end is where AVPlayer itself would play, which is its distance behind live.
        guard let end = item.seekableTimeRanges.last?.timeRangeValue.end else { return false }
        return (end + item.configuredTimeOffsetFromLive - item.currentTime()).seconds >= wanted
    }

    private func setDistance(_ distance: Double?) {
        waitingDistance = nil
        if let seconds = distance {
            if ownOffset == nil { ownOffset = item.configuredTimeOffsetFromLive }
            item.configuredTimeOffsetFromLive = CMTime(seconds: seconds, preferredTimescale: 600)
        } else if let ownOffset {
            item.configuredTimeOffsetFromLive = ownOffset
        }
    }

    private var isStuck: Bool {
        item.status == .readyToPlay && player.timeControlStatus != .paused
            && (player.timeControlStatus == .waitingToPlayAtSpecifiedRate || item.isPlaybackBufferEmpty)
    }

    /// Silent at once, and nothing of it is kept.
    func close() {
        rest()
        layer.removeFromSuperlayer()
        layer.player = nil
        player.replaceCurrentItem(with: nil)
    }

    /// Silent and at a standstill. Its picture stays until `close`.
    func rest() {
        isOver = true
        waitsForJump = false
        player.pause()
        loader.stop()
        watches.forEach { $0.invalidate() }
        watches = []
        notices.forEach(NotificationCenter.default.removeObserver)
        notices = []
        if let clock { player.removeTimeObserver(clock) }
        clock = nil
    }

    private func watch(_ name: Notification.Name, _ then: @escaping @MainActor (LoadedStream, NSError?) -> Void) {
        notices.append(
            NotificationCenter.default.addObserver(forName: name, object: item, queue: nil) { [weak self] note in
                let error = note.userInfo?[AVPlayerItemFailedToPlayToEndTimeErrorKey] as? NSError
                DispatchQueue.main.async { self.map { then($0, error) } }
            }
        )
    }
}
