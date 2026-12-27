import AVFoundation
import KotlinRuntime
import LurkShared
import OSLog
import UIKit

/// What the player tells the core and asks of it.
protocol PlaybackEngine: AnyObject {
    func playlist(id: Int32, address: String) async throws -> String?
    func onState(id: Int32, state: apple.ApplePlayerState)
    func onStall(id: Int32)
    func onPlayhead(id: Int32, epochMillis: Int64)
    func onDelay(id: Int32, seconds: Double)
}

extension apple.ApplePlayerEngine: PlaybackEngine {}

/// The video player of both apps, over AVPlayer. The shared controller gives the orders, and this reports what AVPlayer
/// does at that moment. `PlayerSurface` shows its picture.
///
/// - A load leaves the picture of the one before it on screen until its own is there. Until then it plays unheard.
/// - An interruption that begins while a stream plays ends with it playing again, if the system says so. After unplugged
///   headphones or a refused start it stays paused.
/// - The screen stays on only while a picture moves.
/// - No address in any log line. The system's texts can hold one, so only its error numbers are used.
@MainActor
final class LurkPlayer: KotlinBase, @MainActor apple.ApplePlayer, @unchecked Sendable {
    /// Where the picture is. `PlayerSurface` puts it on a page. Made at first use: SwiftUI makes the app, and the app its
    /// player, before UIKit runs, and a view can't be made until then.
    private(set) lazy var screen = makeScreen()

    private let engine: any PlaybackEngine
    private let now: () -> Date
    private let log: (String) -> Void
    private let makeScreen: () -> PlayerScreen
    private lazy var displayMode = DisplayMode(screen: screen)

    private(set) var current: LoadedStream?
    /// The load before it, while its picture is still the one on screen.
    private(set) var previous: LoadedStream?

    /// The last order, or what the system made of it.
    private var shouldPlay = false
    /// The system paused it, and nobody has said play or pause since.
    private var wasPausedBySystem = false
    private var resumesAfterInterruption = false
    private var notices: [any NSObjectProtocol] = []
    private var doubt: Task<Void, Never>?

    /// AVPlayer repeats an order's outcome up to a few dozen milliseconds later, even when the next order has been given.
    nonisolated private static let echo = Duration.milliseconds(250)

    /// Reports to `engine`, which has to be given this player as well.
    init(
        engine: any PlaybackEngine,
        now: @escaping () -> Date = Date.init,
        log: @escaping (String) -> Void = LurkPlayer.systemLog,
        makeScreen: @escaping () -> PlayerScreen = { PlayerScreen() }
    ) {
        self.engine = engine
        self.now = now
        self.log = log
        self.makeScreen = makeScreen
        super.init()
        // Stream sound is what the viewer came for: it plays with the phone on silent, and other apps' sound stops.
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        watchSystem()
    }

    deinit {
        notices.forEach(NotificationCenter.default.removeObserver)
    }

    // MARK: Orders

    func load(id: Int32, address: String, play: Bool, behindLive: Double?) {
        log("load \(id)")
        keepPicture()
        shouldPlay = play
        wasPausedBySystem = false
        endDoubt()
        guard let url = URL(string: address) else {
            log("load \(id): not an address")
            engine.onState(id: id, state: .STREAM_FAILED)
            return
        }
        let engine = engine
        let stream = LoadedStream(id: id, url: url, behindLive: behindLive) { [weak engine] address in
            try await engine?.playlist(id: id, address: address)
        }
        current = stream
        stream.player.isMuted = previous != nil
        screen.put(stream.layer, behind: previous?.layer)
        stream.start(
            onChange: { [weak self] in self?.changed($0) },
            onStall: { [weak self] in self?.stalled($0) },
            onTick: { [weak self] in self?.tick($0) }
        )
        if play { stream.play() }
        update(stream)
    }

    func play() {
        guard let current, !current.isOver else { return }
        shouldPlay = true
        wasPausedBySystem = false
        endDoubt()
        previous?.play()
        current.play()
        current.reported = nil
        update(current)
    }

    func pause() {
        guard let current, !current.isOver else { return }
        shouldPlay = false
        wasPausedBySystem = false
        resumesAfterInterruption = false
        endDoubt()
        previous?.pause()
        current.pause()
        current.reported = nil
        update(current)
    }

    func seekToLive() {
        guard let current, !current.isOver else { return }
        current.seekToLive()
    }

    func setBehindLive(seconds: Double?) {
        current?.setBehindLive(seconds)
    }

    func unload() {
        shouldPlay = false
        wasPausedBySystem = false
        resumesAfterInterruption = false
        endDoubt()
        previous?.close()
        previous = nil
        current?.close()
        current = nil
        keepScreenOn()
        displayMode.giveBack()
    }

    // MARK: Reports

    /// Makes room for a new load. Only a picture that is really there is worth keeping.
    private func keepPicture() {
        guard let last = current else { return }
        current = nil
        if previous == nil, !last.isOver, last.layer.isReadyForDisplay {
            previous = last
        } else {
            last.close()
        }
    }

    private func changed(_ stream: LoadedStream) {
        guard stream === current, !stream.isOver else {
            // The old picture can stop by itself, and then the screen may go dark.
            keepScreenOn()
            return
        }
        if let failure = stream.failure {
            log("load \(stream.id) failed: \(failure.description)")
            finish(stream, failure.state)
            return
        }
        if stream.hasEnded {
            log("load \(stream.id) ended")
            finish(stream, .ENDED)
            return
        }
        update(stream)
    }

    private func finish(_ stream: LoadedStream, _ state: apple.ApplePlayerState) {
        stream.isOver = true
        endDoubt()
        stream.player.pause()
        stream.loader.stop()
        previous?.close()
        previous = nil
        keepScreenOn()
        engine.onState(id: stream.id, state: state)
    }

    private func pausedBySystem() {
        shouldPlay = false
        wasPausedBySystem = true
        endDoubt()
        previous?.pause()
        current?.pause()
    }

    private func update(_ stream: LoadedStream) {
        if previous != nil, stream.isReady(playing: shouldPlay) {
            stream.player.isMuted = false
            previous?.close()
            previous = nil
        }
        keepScreenOn()
        if stream.item.status == .readyToPlay, previous == nil { displayMode.ask(for: stream.item.asset) }
        guard !contradictsOrder(stream) else {
            giveItAMoment(stream)
            return
        }
        guard let state = state(of: stream), state != stream.reported else { return }
        stream.reported = state
        // Each value handed over stays in memory for good (KT-92451), so only changes are.
        engine.onState(id: stream.id, state: state)
    }

    private func contradictsOrder(_ stream: LoadedStream) -> Bool {
        stream.isStarted && shouldPlay == (stream.player.timeControlStatus == .paused)
    }

    /// What AVPlayer does against the last order is the echo of the one before it, or the system's doing. Only the second
    /// lasts, and then it counts like an order.
    private func giveItAMoment(_ stream: LoadedStream) {
        guard doubt == nil else { return }
        doubt = Task { [weak self, weak stream] in
            try? await Task.sleep(for: Self.echo)
            guard !Task.isCancelled, let self else { return }
            self.doubt = nil
            guard let stream, stream === self.current, !stream.isOver, self.contradictsOrder(stream) else { return }
            if self.shouldPlay {
                self.pausedBySystem()
            } else {
                self.shouldPlay = true
                self.wasPausedBySystem = false
            }
            self.update(stream)
        }
    }

    private func endDoubt() {
        doubt?.cancel()
        doubt = nil
    }

    /// nil before the first order: AVPlayer's own pause until then isn't one.
    private func state(of stream: LoadedStream) -> apple.ApplePlayerState? {
        switch stream.player.timeControlStatus {
        case .paused: stream.isStarted ? .PAUSED : nil
        case .playing: previous == nil ? .PLAYING : .BUFFERING
        default: .BUFFERING
        }
    }

    private func stalled(_ stream: LoadedStream) {
        guard stream === current, !stream.isOver, previous == nil else { return }
        engine.onStall(id: stream.id)
    }

    private func tick(_ stream: LoadedStream) {
        guard stream === current, !stream.isOver, previous == nil, stream.player.timeControlStatus == .playing,
            let date = stream.dateOnScreen
        else { return }
        engine.onPlayhead(id: stream.id, epochMillis: Int64(date.timeIntervalSince1970 * 1000))
        engine.onDelay(id: stream.id, seconds: now().timeIntervalSince(date))
    }

    private func keepScreenOn() {
        let shown = previous ?? current
        let moves = shown.map { shouldPlay && !$0.isOver && $0.player.timeControlStatus == .playing } ?? false
        if UIApplication.shared.isIdleTimerDisabled != moves { UIApplication.shared.isIdleTimerDisabled = moves }
    }

    // MARK: The system

    private func watchSystem() {
        watch(AVAudioSession.interruptionNotification) { player, note in
            let type = note[AVAudioSessionInterruptionTypeKey] as? UInt
            switch type.flatMap(AVAudioSession.InterruptionType.init) {
            case .began: player.interrupted()
            case .ended:
                let options = AVAudioSession.InterruptionOptions(
                    rawValue: note[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0
                )
                player.interruptionEnded(shouldResume: options.contains(.shouldResume))
            default: break
            }
        }
        watch(AVAudioSession.routeChangeNotification) { player, note in
            let reason = note[AVAudioSessionRouteChangeReasonKey] as? UInt
            if reason.flatMap(AVAudioSession.RouteChangeReason.init) == .oldDeviceUnavailable { player.unplugged() }
        }
        watch(AVPlayer.rateDidChangeNotification) { player, note in
            let reason = note[AVPlayer.rateDidChangeReasonKey] as? AVPlayer.RateDidChangeReason
            if reason == .audioSessionInterrupted { player.interrupted() }
        }
        watch(AVAudioSession.mediaServicesWereResetNotification) { player, _ in player.lostMediaServices() }
    }

    private func watch(
        _ name: Notification.Name, _ then: @escaping @MainActor (LurkPlayer, [AnyHashable: Any]) -> Void
    ) {
        notices.append(
            NotificationCenter.default.addObserver(forName: name, object: nil, queue: nil) { [weak self] note in
                let info = note.userInfo ?? [:]
                DispatchQueue.main.async { self.map { then($0, info) } }
            }
        )
    }

    /// AVPlayer may have paused before the notice came, and it may say so itself. So this can come twice.
    private func interrupted() {
        guard let current, !current.isOver, shouldPlay || wasPausedBySystem else { return }
        resumesAfterInterruption = true
        if shouldPlay { pausedBySystem() }
        update(current)
    }

    private func interruptionEnded(shouldResume: Bool) {
        let resumes = resumesAfterInterruption && shouldResume
        resumesAfterInterruption = false
        // Without a resume it's an ordinary pause from here on, which the next interruption leaves alone.
        wasPausedBySystem = false
        if resumes { play() }
    }

    private func unplugged() {
        guard let current, !current.isOver, shouldPlay else { return }
        pausedBySystem()
        // Not to be taken for an interruption that comes later.
        wasPausedBySystem = false
        update(current)
    }

    /// Every player made before this is dead. A new load works.
    private func lostMediaServices() {
        guard let current, !current.isOver else { return }
        log("load \(current.id) failed: media services were reset")
        finish(current, .NETWORK_FAILED)
    }

    nonisolated static func systemLog(_ line: String) {
        Logger(subsystem: "io.github.kemurixd.lurk", category: "player").notice("\(line, privacy: .public)")
    }
}
