import AVFoundation
import KotlinRuntime
import LurkShared
import OSLog
import UIKit

/// What the player tells the core and asks of it.
protocol PlaybackEngine: AnyObject {
    /// Gives the order to play, to live first if need be.
    func play()
    func playlist(id: Int32, address: String) async throws -> String?
    func onState(id: Int32, state: apple.ApplePlayerState)
    func onStall(id: Int32)
    func onJumpRefused(id: Int32)
    func onPlayhead(id: Int32, epochMillis: Int64)
    func onDelay(id: Int32, seconds: Double)
}

extension apple.ApplePlayerEngine: PlaybackEngine {}

/// The video player of both apps, over AVPlayer. The shared controller gives the orders, and this reports what AVPlayer
/// does at that moment. `PlayerSurface` shows its picture.
///
/// - A load leaves the picture of the one before it on screen until its own is there. Until then it plays unheard.
/// - An interruption that begins while a stream plays ends with it playing again, if the system says so. After
///   unplugged headphones or a refused start it stays paused.
/// - The screen stays on only while a picture moves.
/// - No address in any log line. The system's texts can hold one, so only its error numbers are used.
@MainActor
final class LurkPlayer: KotlinBase, @MainActor apple.ApplePlayer, @unchecked Sendable {
    /// Where the picture is. `PlayerSurface` puts it on a page. Made at first use: SwiftUI makes the app, and the app
    /// its player, before UIKit runs, and a view can't be made until then.
    private(set) lazy var screen = makeScreen()

    private let engine: any PlaybackEngine
    private let now: () -> Date
    private let log: (String) -> Void
    private let makeScreen: () -> PlayerScreen
    private lazy var displayMode = DisplayMode(screen: screen)

    private(set) var current: LoadedStream?
    /// The load before it, while its picture is still the one on screen.
    private(set) var previous: LoadedStream?

    /// The stream that was unloaded, at a standstill. Its last picture stays for as long as a page shows it, or until
    /// the next stream has one: while the core reconnects, and while the preview goes back to the list.
    private(set) var left: LoadedStream?
    /// From when the picture is on no page. It has none for a moment when another page takes it over.
    private static let leaving = Duration.milliseconds(500)
    /// The next load shows something else, so there is nothing to bridge.
    private var isChanging = false

    /// The last order, or what the system made of it.
    private var shouldPlay = false
    /// The system paused it, and nobody has said play or pause since.
    private var wasPausedBySystem = false
    private var resumesAfterInterruption = false
    private var system: SystemEvents?
    private var doubt: Task<Void, Never>?

    /// The plays of a short while ago. AVPlayer may report the pause before each of them once more, with its rate and
    /// its reason like a new one, and as late as the machine is busy. After several quick presses that comes even when
    /// it has been seen playing since.
    private var recentPlays = 0
    private var playedAt = ContinuousClock.now

    /// How long AVPlayer may act against the last order before something is done about it. An echo is mostly over in a
    /// few dozen milliseconds, and a notice that says why the system paused has come by then.
    private let patience: Duration
    nonisolated static let usualPatience = Duration.milliseconds(250)

    /// Reports to `engine`, which has to be given this player as well.
    init(
        engine: any PlaybackEngine,
        now: @escaping () -> Date = Date.init,
        patience: Duration = LurkPlayer.usualPatience,
        log: @escaping (String) -> Void = LurkPlayer.systemLog,
        makeScreen: @escaping () -> PlayerScreen = { PlayerScreen() }
    ) {
        self.engine = engine
        self.now = now
        self.patience = patience
        self.log = log
        self.makeScreen = makeScreen
        super.init()
        setUpSound()
        system = SystemEvents { [weak self] in self?.handle($0) }
    }

    /// Stream sound is what the viewer came for: it plays with the phone on silent, and other apps' sound stops.
    private func setUpSound() {
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
    }

    // MARK: Orders

    func load(id: Int32, address: String, play: Bool, behindLive: Double?) {
        log("load \(id)")
        isChanging = false
        keepPicture(standsStill: play && !shouldPlay)
        shouldPlay = play
        recentPlays = 0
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
        screen.put(stream.layer, behind: (previous ?? left)?.layer)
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
        recentPlays += 1
        playedAt = .now
        shouldPlay = true
        wasPausedBySystem = false
        resumesAfterInterruption = false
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

    func setBehindLive(seconds: Double?) {
        current?.setBehindLive(seconds)
    }

    func unload() {
        shouldPlay = false
        wasPausedBySystem = false
        resumesAfterInterruption = false
        endDoubt()
        keepLastPicture()
        previous?.close()
        previous = nil
        current?.close()
        current = nil
        keepScreenOn()
        displayMode.giveBack()
    }

    /// Another stream is about to be opened. The last picture of this one isn't kept for it.
    func willChange() {
        isChanging = true
        letGo()
    }

    /// A try to reconnect that never had a picture leaves the one from before it.
    private func keepLastPicture() {
        guard screen.window != nil, !isChanging else { return letGo() }
        guard let shown = previous ?? current, shown.hasPicture else { return }
        letGo()
        shown.rest()
        left = shown
        if shown === previous { previous = nil } else { current = nil }
        screen.onLeave = { [weak self] in self?.letGoUnlessShown() }
    }

    private func letGoUnlessShown() {
        Task { [weak self] in
            try? await Task.sleep(for: Self.leaving)
            if let self, self.screen.window == nil { self.letGo() }
        }
    }

    private func letGo() {
        left?.close()
        left = nil
    }

    // MARK: Reports

    /// Makes room for a new load. Only a picture that is really there is worth keeping.
    private func keepPicture(standsStill: Bool) {
        guard let last = current else { return }
        current = nil
        if previous == nil, !last.isOver, last.hasPicture {
            previous = last.kept(still: standsStill)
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
        resumesAfterInterruption = false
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
        if left != nil, stream.isReady(playing: shouldPlay) { letGo() }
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
        stream.isStarted && shouldPlay == (stream.status == .paused)
    }

    /// What AVPlayer does against the last order is the echo of the one before it, or the system's doing. An echo of a
    /// pause comes once, so giving the play once more ends it. What is there after that counts like an order.
    private func giveItAMoment(_ stream: LoadedStream) {
        guard doubt == nil else { return }
        doubt = Task { [patience, weak self, weak stream] in
            try? await Task.sleep(for: patience)
            guard !Task.isCancelled, let self else { return }
            self.doubt = nil
            guard let stream, stream === self.current, !stream.isOver, self.contradictsOrder(stream) else { return }
            if self.shouldPlay, self.recentPlays > 0 {
                self.recentPlays -= 1
                self.previous?.play()
                stream.play()
            } else if self.shouldPlay {
                self.pausedBySystem()
            } else {
                self.shouldPlay = true
                self.wasPausedBySystem = false
                // If that was only the echo of a play, the pause that was ordered is still to come, and it has to hold.
                self.recentPlays = 0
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
        switch stream.status {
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
        stream.catchUpWithDistance()
        // This comes every second while it plays, but at the start as well, which is too early.
        if doubt == nil, stream.player.timeControlStatus == .playing, playedAt.duration(to: .now) > .seconds(1) {
            recentPlays = 0
        }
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
}

// MARK: The system

extension LurkPlayer {
    func seekToLive() { jump { _ in nil } }

    func seekBehindLive(seconds: Double) { jump { [now] in $0.place(behindLive: seconds, now: now()) } }

    private func jump(to place: (LoadedStream) -> CMTime?) {
        guard let current, !current.isOver else { return }
        current.seekToLive(place: place(current)) { [engine, id = current.id] in engine.onJumpRefused(id: id) }
    }
}

extension LurkPlayer {
    private func handle(_ event: SystemEvent) {
        switch event {
        case .interrupted: interrupted()
        case .interruptionEnded(let shouldResume): interruptionEnded(shouldResume: shouldResume)
        case .unplugged: unplugged()
        case .lostMediaServices: lostMediaServices()
        }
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
        // By way of the core, which knows whether the picture is too far behind live by now.
        if resumes { engine.play() }
    }

    /// Also during an interruption: after it the sound would go on aloud.
    private func unplugged() {
        resumesAfterInterruption = false
        if let current, !current.isOver, shouldPlay {
            pausedBySystem()
            update(current)
        }
        // Not to be taken for an interruption that comes later.
        wasPausedBySystem = false
    }

    /// Every player made before this is dead, and the sound is as if it had never been set up. A new load works.
    private func lostMediaServices() {
        setUpSound()
        guard let current, !current.isOver else { return }
        log("load \(current.id) failed: media services were reset")
        finish(current, .NETWORK_FAILED)
    }

    nonisolated static func systemLog(_ line: String) {
        Logger(subsystem: "io.github.kemurixd.lurk", category: "player").notice("\(line, privacy: .public)")
    }
}
