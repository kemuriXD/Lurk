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

    /// Items can't share one: a collector that has served an item ends the app when it is given to the next.
    let dateRanges = AVPlayerItemMetadataCollector(identifiers: nil, classifyingLabels: nil)
    private let listener = DateRangeListener()

    /// Play or pause has been asked for, so a pause from now on is a real one. AVPlayer also starts out paused.
    private(set) var isStarted = false
    private(set) var hasEnded = false
    /// It has ended or failed and takes no more orders.
    var isOver = false
    /// The state the core was told last.
    var reported: apple.ApplePlayerState?

    /// AVPlayer gave up on the way, which its item's status doesn't show.
    private var hasBrokenOff = false
    private var breakOffError: NSError?
    private var seeks = 0
    private var ownOffset: CMTime?
    private var watches: [NSKeyValueObservation] = []
    private var notices: [any NSObjectProtocol] = []
    private var clock: Any?

    init(id: Int32, url: URL, behindLive: Double?, fetch: @escaping PlaylistLoader.Fetch) {
        self.id = id
        loader = PlaylistLoader(fetch: fetch)
        let asset = AVURLAsset(url: url)
        asset.resourceLoader.setDelegate(loader, queue: loader.queue)
        item = AVPlayerItem(asset: asset)
        dateRanges.setDelegate(listener, queue: .main)
        item.add(dateRanges)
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
            DispatchQueue.main.async { self.map(onChange) }
        }
        watches = [
            player.observe(\.timeControlStatus) { _, _ in changed() },
            player.observe(\.rate) { _, _ in changed() },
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

    func play() {
        isStarted = true
        player.play()
    }

    func pause() {
        isStarted = true
        player.pause()
    }

    /// Paused by an order or by the system. `timeControlStatus` can't tell: after a quick pause and play it says paused
    /// once more, as late as the machine is busy. The rate is what AVPlayer is set to, also while it waits for data.
    var isHalted: Bool { player.rate == 0 }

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

    func seekToLive() {
        // AVFoundation ends the app over a seek before the item is ready. It starts at live anyway.
        guard item.status == .readyToPlay else { return }
        seeks += 1
        item.seek(to: .positiveInfinity) { [weak self] _ in
            DispatchQueue.main.async { self?.seeks -= 1 }
        }
    }

    /// Counts for the start and for every jump to live after this.
    func setBehindLive(_ seconds: Double?) {
        if let seconds {
            if ownOffset == nil { ownOffset = item.configuredTimeOffsetFromLive }
            item.configuredTimeOffsetFromLive = CMTime(seconds: seconds, preferredTimescale: 600)
        } else if let ownOffset {
            item.configuredTimeOffsetFromLive = ownOffset
        }
    }

    /// Silent at once, and nothing of it is kept.
    func close() {
        isOver = true
        player.pause()
        loader.stop()
        watches.forEach { $0.invalidate() }
        watches = []
        notices.forEach(NotificationCenter.default.removeObserver)
        notices = []
        if let clock { player.removeTimeObserver(clock) }
        clock = nil
        item.remove(dateRanges)
        layer.removeFromSuperlayer()
        layer.player = nil
        player.replaceCurrentItem(with: nil)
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

/// The core reads the date ranges in the playlists it fetches, so there is nothing to do here. But a collector must
/// have a delegate and a queue: without them AVFoundation 27 waits for itself at the first date range and ends the app.
private final class DateRangeListener: NSObject, AVPlayerItemMetadataCollectorPushDelegate {
    func metadataCollector(
        _: AVPlayerItemMetadataCollector, didCollect _: [AVDateRangeMetadataGroup], indexesOfNewGroups _: IndexSet,
        indexesOfModifiedGroups _: IndexSet
    ) {}
}
