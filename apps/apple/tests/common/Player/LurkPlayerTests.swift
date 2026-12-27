import AVFoundation
import LurkShared
import OSLog
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// With AVPlayer itself, the playlists of a made-up channel and a video of a few kilobytes. Nothing leaves the machine.
@MainActor
@Suite(.serialized)
final class LurkPlayerTests {
    private let engine = FakeEngine()
    private var lines: [String] = []
    private lazy var player = LurkPlayer(engine: engine, log: { [weak self] in self?.lines.append($0) })

    private func load(_ id: Int32, _ mood: Broadcast.Mood = .onAir, play: Bool = true) async {
        engine.channels[id] = await Broadcast(mood)
        player.load(id: id, address: Broadcast.address, play: play, behindLive: nil)
    }

    private func loadAndPlay(_ id: Int32) async throws {
        await load(id)
        try await until("load \(id) plays") { self.engine.states(of: id).last == .PLAYING }
    }

    /// Gives up after fifteen seconds, which is far more than any of these needs.
    private func until(
        _ what: String, _ location: SourceLocation = #_sourceLocation, _ met: () -> Bool
    ) async throws {
        let end = ContinuousClock.now + .seconds(15)
        while !met() {
            try #require(
                ContinuousClock.now < end, "\(what): never. \(engine.states) \(lines)", sourceLocation: location)
            try await Task.sleep(for: .milliseconds(20))
        }
    }

    /// Long enough for something wrong to show itself.
    private func aMoment() async throws { try await Task.sleep(for: .milliseconds(1200)) }

    private func post(_ name: Notification.Name, _ info: [AnyHashable: Any]) {
        NotificationCenter.default.post(name: name, object: AVAudioSession.sharedInstance(), userInfo: info)
    }

    private func beginInterruption() {
        post(
            AVAudioSession.interruptionNotification,
            [AVAudioSessionInterruptionTypeKey: AVAudioSession.InterruptionType.began.rawValue]
        )
    }

    private func endInterruption(shouldResume: Bool) {
        let options: AVAudioSession.InterruptionOptions = shouldResume ? .shouldResume : []
        post(
            AVAudioSession.interruptionNotification,
            [
                AVAudioSessionInterruptionTypeKey: AVAudioSession.InterruptionType.ended.rawValue,
                AVAudioSessionInterruptionOptionKey: options.rawValue,
            ]
        )
    }

    // MARK: Loads

    @Test func aStreamBuffersAndThenPlays() async throws {
        try await loadAndPlay(1)
        #expect(engine.states(of: 1) == [.BUFFERING, .PLAYING])
        #expect(player.current?.player.isMuted == false)
        player.unload()
    }

    @Test func anOldLoadIsIgnored() async throws {
        try await loadAndPlay(1)
        let old = try #require(player.current)
        try await loadAndPlay(2)
        let reported = engine.states(of: 1)

        NotificationCenter.default.post(name: AVPlayerItem.didPlayToEndTimeNotification, object: old.item)
        NotificationCenter.default.post(name: AVPlayerItem.playbackStalledNotification, object: old.item)
        old.player.play()
        try await aMoment()

        #expect(engine.states(of: 1) == reported)
        #expect(engine.stalls.isEmpty)
        #expect(engine.states(of: 2) == [.BUFFERING, .PLAYING])
        player.unload()
    }

    /// The first one never had a picture, so there is nothing to keep.
    @Test func aLoadThatIsReplacedBeforeItPlaysIsDropped() async throws {
        await load(1, .silent)
        let first = try #require(player.current)
        try await loadAndPlay(2)
        engine.channels[1]?.mood = .onAir
        try await aMoment()

        #expect(player.previous == nil)
        #expect(first.player.currentItem == nil)
        #expect(engine.states(of: 1) == [.BUFFERING])
        player.unload()
    }

    @Test func theOldPictureStaysUntilTheNewIsReady() async throws {
        try await loadAndPlay(1)
        let old = try #require(player.current)
        try await until("a picture") { old.layer.isReadyForDisplay }

        await load(2, .silent)
        let new = try #require(player.current)
        try await aMoment()
        #expect(player.previous === old)
        #expect(player.screen.layer.sublayers == [new.layer, old.layer])
        #expect(old.player.timeControlStatus == .playing)
        #expect(!old.player.isMuted)
        #expect(new.player.isMuted)
        #expect(engine.states(of: 2) == [.BUFFERING])

        engine.channels[2]?.mood = .onAir
        try await until("the new one plays") { self.engine.states(of: 2).last == .PLAYING }
        #expect(new.layer.isReadyForDisplay)
        #expect(player.previous == nil)
        #expect(player.screen.layer.sublayers == [new.layer])
        #expect(old.player.currentItem == nil)
        #expect(!new.player.isMuted)
        #expect(engine.states(of: 2) == [.BUFFERING, .PLAYING])
        player.unload()
    }

    @Test(arguments: [0, 100, 400])
    func unloadWhileLoadingNeverPlays(afterMilliseconds wait: Int) async throws {
        await load(1, wait == 0 ? .silent : .onAir)
        let stream = try #require(player.current)
        try await Task.sleep(for: .milliseconds(wait))
        let reported = engine.states.count
        player.unload()
        engine.channels[1]?.mood = .onAir
        try await aMoment()

        #expect(player.current == nil)
        #expect(stream.player.rate == 0)
        #expect(stream.player.currentItem == nil)
        #expect(engine.states.count == reported)
        #expect(!UIApplication.shared.isIdleTimerDisabled)
    }

    // MARK: Play and pause

    @Test func aStreamLoadedPausedWaitsForPlay() async throws {
        await load(1, play: false)
        try await until("loaded") { self.player.current?.item.status == .readyToPlay }
        try await aMoment()
        // AVPlayer is paused before its first play as well, and that is no news.
        #expect(engine.states.isEmpty)

        player.play()
        try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
        player.unload()
    }

    @Test func aPauseWhileLoadingHolds() async throws {
        await load(1, .silent)
        player.pause()
        #expect(engine.states(of: 1) == [.BUFFERING, .PAUSED])
        engine.channels[1]?.mood = .onAir
        try await aMoment()
        #expect(engine.states(of: 1) == [.BUFFERING, .PAUSED])
        #expect(player.current?.player.rate == 0)
        player.unload()
    }

    @Test func aLatePlayingNeverUndoesAPause() async throws {
        try await loadAndPlay(1)
        player.pause()
        player.play()
        player.pause()
        try await aMoment()
        #expect(engine.states(of: 1).last == .PAUSED)
        player.unload()
    }

    /// AVPlayer reports a pause once more a little later. After a quick play that looks as if the system had paused it.
    @Test func aQuickPauseAndPlayGoesOnPlaying() async throws {
        try await loadAndPlay(1)
        for wait in 0..<40 {
            player.pause()
            try await Task.sleep(for: .milliseconds(wait))
            player.play()
            try await until("plays again after \(wait) ms") { self.engine.states(of: 1).last == .PLAYING }
        }
        #expect(engine.states(of: 1).filter { $0 == .PAUSED }.count == 40)
        player.unload()
    }

    /// And the other way round.
    @Test func aQuickPlayAndPauseStaysPaused() async throws {
        try await loadAndPlay(1)
        player.pause()
        for wait in 0..<40 {
            player.play()
            try await Task.sleep(for: .milliseconds(wait))
            player.pause()
            let count = engine.states.count
            try await Task.sleep(for: .milliseconds(80))
            #expect(engine.states.count == count, "after \(wait) ms: \(engine.states.suffix(4))")
        }
        player.unload()
    }

    /// Such as picture in picture, which has a button of its own.
    @Test func whatTheSystemStartsCounts() async throws {
        try await loadAndPlay(1)
        player.pause()
        player.current?.player.play()
        try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
        try await aMoment()
        #expect(engine.states(of: 1).last == .PLAYING)
        player.unload()
    }

    @Test func anOrderThatChangesNothingIsAnsweredToo() async throws {
        try await loadAndPlay(1)
        player.play()
        player.pause()
        player.pause()
        #expect(engine.states(of: 1) == [.BUFFERING, .PLAYING, .PLAYING, .PAUSED, .PAUSED])
        player.unload()
    }

    // MARK: The system

    @Test func anInterruptionResumesOnlyIfItWasPlaying() async throws {
        try await loadAndPlay(1)
        beginInterruption()
        try await until("paused") { self.engine.states(of: 1).last == .PAUSED }
        #expect(player.current?.player.rate == 0)
        endInterruption(shouldResume: true)
        try await until("plays again") { self.engine.states(of: 1).last == .PLAYING }

        player.pause()
        beginInterruption()
        endInterruption(shouldResume: true)
        try await aMoment()
        #expect(engine.states(of: 1).last == .PAUSED)
        #expect(player.current?.player.rate == 0)
        player.unload()
    }

    @Test func anInterruptionResumesOnlyWhenTheSystemSaysSo() async throws {
        try await loadAndPlay(1)
        beginInterruption()
        endInterruption(shouldResume: false)
        try await aMoment()
        #expect(engine.states(of: 1).last == .PAUSED)

        // Neither does a later one, which began while it was paused.
        beginInterruption()
        endInterruption(shouldResume: true)
        try await aMoment()
        #expect(engine.states(of: 1).last == .PAUSED)
        player.unload()
    }

    /// AVPlayer pauses itself for an interruption, sometimes before the notice of it comes.
    @Test func aPauseByAVPlayerItselfCountsAsThatInterruption() async throws {
        try await loadAndPlay(1)
        player.current?.player.pause()
        try await until("paused") { self.engine.states(of: 1).last == .PAUSED }
        beginInterruption()
        endInterruption(shouldResume: true)
        try await until("plays again") { self.engine.states(of: 1).last == .PLAYING }
        player.unload()
    }

    @Test func aPauseDuringAnInterruptionHolds() async throws {
        try await loadAndPlay(1)
        beginInterruption()
        try await until("paused") { self.engine.states(of: 1).last == .PAUSED }
        player.pause()
        endInterruption(shouldResume: true)
        try await aMoment()
        #expect(engine.states(of: 1).last == .PAUSED)
        player.unload()
    }

    @Test func unpluggedHeadphonesPauseItForGood() async throws {
        try await loadAndPlay(1)
        post(
            AVAudioSession.routeChangeNotification,
            [AVAudioSessionRouteChangeReasonKey: AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue]
        )
        try await until("paused") { self.engine.states(of: 1).last == .PAUSED }
        beginInterruption()
        endInterruption(shouldResume: true)
        try await aMoment()
        #expect(engine.states(of: 1).last == .PAUSED)
        player.unload()
    }

    @Test func theScreenStaysOnOnlyWhilePlaying() async throws {
        let app = UIApplication.shared
        await load(1, .silent)
        #expect(!app.isIdleTimerDisabled)
        engine.channels[1]?.mood = .onAir
        try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
        #expect(app.isIdleTimerDisabled)
        player.pause()
        #expect(!app.isIdleTimerDisabled)
        player.play()
        try await until("plays again") { self.engine.states(of: 1).last == .PLAYING }
        #expect(app.isIdleTimerDisabled)
        player.unload()
        #expect(!app.isIdleTimerDisabled)
    }

    // MARK: Ends and failures

    @Test func aFailedPlaylistIsANetworkFailure() async throws {
        await load(1, .unreachable)
        try await until("failed") { self.engine.states(of: 1).last != .BUFFERING }
        #expect(engine.states(of: 1) == [.BUFFERING, .NETWORK_FAILED])
        player.play()
        player.pause()
        try await aMoment()
        #expect(engine.states(of: 1) == [.BUFFERING, .NETWORK_FAILED])
        player.unload()
    }

    @Test func somethingThatIsNoPlaylistIsANetworkFailure() async throws {
        await load(1, .nonsense)
        try await until("failed") { self.engine.states(of: 1).last != .BUFFERING }
        #expect(engine.states(of: 1) == [.BUFFERING, .NETWORK_FAILED])
        #expect(lines.last?.contains("no playlist") == true, "\(lines)")
        player.unload()
    }

    @Test func aFormatThatCannotPlayIsAStreamFailure() async throws {
        await load(1, .unplayable)
        try await until("failed") { self.engine.states(of: 1).last != .BUFFERING }
        #expect(engine.states(of: 1) == [.BUFFERING, .STREAM_FAILED])
        player.unload()
    }

    /// Reported as a pause, the stream would come back paused after the reconnect.
    @Test func losingTheNetworkIsNotAPause() async throws {
        try await loadAndPlay(1)
        engine.channels[1]?.mood = .unreachable
        try await until("stops") { self.engine.states(of: 1).last != .PLAYING }
        try await aMoment()
        let states = engine.states(of: 1)
        #expect(!states.contains(.PAUSED) && !states.contains(.STREAM_FAILED), "\(states)")
        player.unload()
    }

    @Test func aFailureSilencesTheOldPictureToo() async throws {
        try await loadAndPlay(1)
        let old = try #require(player.current)
        await load(2, .unreachable)
        try await until("failed") { self.engine.states(of: 2).last == .NETWORK_FAILED }
        #expect(old.player.rate == 0)
        #expect(!UIApplication.shared.isIdleTimerDisabled)
        player.unload()
    }

    @Test func theEndIsNotAPause() async throws {
        try await loadAndPlay(1)
        engine.channels[1]?.mood = .over
        try await until("ended") { self.engine.states(of: 1).last == .ENDED }
        try await aMoment()
        #expect(!engine.states(of: 1).contains(.PAUSED))
        #expect(engine.states(of: 1).last == .ENDED)
        #expect(!UIApplication.shared.isIdleTimerDisabled)
        player.unload()
    }

    @Test func aDryStreamStallsAndBuffers() async throws {
        try await loadAndPlay(1)
        engine.channels[1]?.mood = .stuck
        try await until("waits") { self.engine.states(of: 1).last == .BUFFERING }
        try await until("stalled") { self.engine.stalls == [1] }
        #expect(!UIApplication.shared.isIdleTimerDisabled)
        player.unload()
    }

    // MARK: Time

    @Test func theDelayIsTheClockMinusTheDateOnScreen() async throws {
        try await loadAndPlay(1)
        try await until("a delay") { self.engine.delays.count > 1 && self.engine.playheads.count > 1 }
        // It starts three pieces from the end of a playlist that ends now, and falls behind by what loading takes.
        let delay = try #require(engine.delays.last)
        #expect(delay.id == 1)
        #expect((5.5...9).contains(delay.seconds), "\(delay.seconds)")
        let playhead = try #require(engine.playheads.last)
        let behind = Date().timeIntervalSince1970 - Double(playhead.epochMillis) / 1000
        #expect(abs(behind - delay.seconds) < 1.5)
        player.unload()
    }

    @Test func aJumpToLiveGivesNoDelayUntilItIsThere() async throws {
        try await loadAndPlay(1)
        player.pause()
        try await Task.sleep(for: .seconds(3))
        let stream = try #require(player.current)
        let before = try #require(stream.dateOnScreen)

        player.seekToLive()
        #expect(stream.dateOnScreen == nil)
        try await until("there") { stream.dateOnScreen != nil }
        #expect(try #require(stream.dateOnScreen).timeIntervalSince(before) > 1.5)
        player.unload()
    }

    @Test func aDistanceFromLiveIsForThisStreamAndCanBeTakenBack() async throws {
        await load(1)
        let item = try #require(player.current?.item)
        let own = item.configuredTimeOffsetFromLive
        player.setBehindLive(seconds: 10)
        #expect(item.configuredTimeOffsetFromLive.seconds == 10)
        player.setBehindLive(seconds: nil)
        #expect(item.configuredTimeOffsetFromLive == own)
        player.unload()
    }

    // MARK: What is kept

    @Test func everythingIsReleasedAfterUnload() async throws {
        weak var oldPlayer: AVPlayer?
        weak var newPlayer: AVPlayer?
        weak var item: AVPlayerItem?
        weak var loader: PlaylistLoader?
        weak var stream: LoadedStream?
        weak var waiting: PlaylistLoader?
        try await loadAndPlay(1)
        oldPlayer = player.current?.player
        try await loadAndPlay(2)
        newPlayer = player.current?.player
        item = player.current?.item
        loader = player.current?.loader
        stream = player.current
        await load(3, .silent)
        waiting = player.current?.loader
        #expect(newPlayer != nil && item != nil && loader != nil && stream != nil && waiting != nil)
        player.unload()

        try await until("released") {
            oldPlayer == nil && newPlayer == nil && item == nil && loader == nil && stream == nil && waiting == nil
        }
        #expect(player.screen.layer.sublayers?.isEmpty ?? true)
    }

    @Test func thePlayerItselfIsReleased() async throws {
        weak var gone: LurkPlayer?
        do {
            let player = LurkPlayer(engine: engine, log: { _ in })
            gone = player
            player.load(id: 9, address: Broadcast.address, play: true, behindLive: nil)
            player.unload()
        }
        // The core can hold it, so Kotlin decides when it goes, and that is only once new things pile up.
        let channel = Lurk.core.model.ChannelRef(platform: .TWITCH, login: String(repeating: "a", count: 16000))
        try await until("released") {
            for _ in 0..<100 { autoreleasepool { _ = channel.description } }
            return gone == nil
        }
    }

    @Test func everyItemHasACollectorOfItsOwn() async throws {
        await load(1)
        let first = try #require(player.current)
        await load(2)
        let second = try #require(player.current)
        #expect(first.dateRanges !== second.dateRanges)
        #expect(second.item.mediaDataCollectors == [second.dateRanges])
        player.unload()
    }

    /// Without a queue to tell someone on, system 27 ends the app at the first date range. Every Twitch playlist has one.
    @Test func aCollectorHasAQueueToReportOn() async throws {
        await load(1)
        let stream = try #require(player.current)
        #expect(stream.dateRanges.delegate != nil)
        #expect(stream.dateRanges.delegateQueue === DispatchQueue.main)
        player.unload()
    }

    /// The app makes its player before UIKit runs.
    @Test func thePictureIsOnlyMadeOnceItIsNeeded() async throws {
        var made = 0
        let makeScreen = {
            made += 1
            return PlayerScreen()
        }
        let player = LurkPlayer(engine: engine, log: { _ in }, makeScreen: makeScreen)
        #expect(made == 0)
        engine.channels[1] = await Broadcast()
        player.load(id: 1, address: Broadcast.address, play: true, behindLive: nil)
        _ = player.screen
        player.unload()
        #expect(made == 1)
    }

    /// Turning a phone lays the page out anew.
    @Test func anotherSurfaceTakesThePictureOver() async throws {
        try await loadAndPlay(1)
        let stream = try #require(player.current)
        let first = UIHostingController(rootView: PlayerSurface(player: player))
        let second = UIHostingController(rootView: PlayerSurface(player: player))
        let window = try testWindow()
        for page in [first, second] {
            window.rootViewController = page
            window.isHidden = false
            page.view.layoutIfNeeded()
        }
        #expect(player.screen.isDescendant(of: second.view))
        #expect(stream.layer.superlayer === player.screen.layer)
        #expect(player.current === stream)
        #expect(engine.states(of: 1) == [.BUFFERING, .PLAYING])
        player.unload()
    }

    // MARK: Addresses

    @Test func noAddressInAnyLogLine() async throws {
        let start = Date()
        // As the app logs, so that the lines end up where the system's own do.
        let player = LurkPlayer(
            engine: engine,
            log: { [weak self] in
                self?.lines.append($0)
                LurkPlayer.systemLog($0)
            })
        for (id, mood) in [
            (Int32(1), Broadcast.Mood.onAir), (2, .unreachable), (3, .nonsense), (4, .unplayable), (5, .over),
        ] {
            engine.channels[id] = await Broadcast(mood)
            player.load(id: id, address: Broadcast.address, play: true, behindLive: nil)
            try await until("load \(id)") { ![nil, .BUFFERING].contains(self.engine.states(of: id).last) }
        }
        player.load(id: 6, address: "", play: true, behindLive: nil)
        // Leaving while playlists are on their way.
        for id in Int32(7)...12 {
            engine.channels[id] = await Broadcast()
            player.load(id: id, address: Broadcast.address, play: true, behindLive: nil)
            try await Task.sleep(for: .milliseconds(Int(id - 7) * 15))
            player.unload()
        }
        try await aMoment()
        lines.append("\(player) \(player.debugDescription) \(engine.states)")
        player.unload()
        #expect(lines.count > 6)
        #expect(
            !lines.contains { $0.contains("example") || $0.contains("sig=") || $0.contains("127.0.0.1") }, "\(lines)")

        // Everything this process has logged since, the system's parts included. Only playlists count there: AVPlayer
        // loads the pieces by itself, and the system logs the address of one that is cancelled halfway.
        let store = try OSLogStore(scope: .currentProcessIdentifier)
        let entries = try store.getEntries(at: store.position(date: start)).map(\.composedMessage)
        #expect(entries.contains { $0.contains("load 2 failed") })
        #expect(!entries.contains { $0.contains(Broadcast.grant) })
    }
}
