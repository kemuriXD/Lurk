import Foundation
import Testing

@testable import LurkApple

/// With AVPlayer itself, the playlists of a made-up channel and a video of a few kilobytes. Nothing leaves the machine.
/// One after the other: they share the app's screen and its sound.
@Suite(.serialized)
enum LurkPlayerTests {}

/// A player that reports to a made-up core, for one test.
@MainActor
class PlayerStage {
    let engine = FakeEngine()
    var lines: [String] = []
    /// What the player takes for the time. To be set before its first use, like `patience`.
    var clock: () -> Date = Date.init
    var patience = LurkPlayer.usualPatience
    private(set) lazy var player = {
        let player = LurkPlayer(
            engine: engine, now: clock, patience: patience, log: { [weak self] in self?.lines.append($0) })
        engine.onPlay = { [weak player] in player?.play() }
        return player
    }()

    func load(_ id: Int32, _ mood: Broadcast.Mood = .onAir, play: Bool = true) async {
        engine.channels[id] = await Broadcast(mood)
        player.load(id: id, address: Broadcast.address, play: play, behindLive: nil)
    }

    func loadAndPlay(_ id: Int32) async throws {
        await load(id)
        try await until("load \(id) plays") { self.engine.states(of: id).last == .PLAYING }
    }

    /// Gives up after fifteen seconds, which is far more than any of these needs.
    func until(
        _ what: String, _ location: SourceLocation = #_sourceLocation, _ met: () -> Bool
    ) async throws {
        let end = ContinuousClock.now + .seconds(15)
        while !met() {
            try #require(
                ContinuousClock.now < end, "\(what): never. \(engine.states) \(lines)", sourceLocation: location)
            try await Task.sleep(for: .milliseconds(20))
        }
    }

    /// The same for what has to last: it counts once it has been so for a whole moment without a break. How long it
    /// takes until then is up to the machine.
    func untilItStays(
        _ what: String, _ location: SourceLocation = #_sourceLocation, _ met: @escaping () -> Bool
    ) async throws {
        var since: ContinuousClock.Instant?
        try await until(what, location) {
            guard met() else {
                since = nil
                return false
            }
            let from = since ?? .now
            since = from
            return from.duration(to: .now) > .milliseconds(1200)
        }
    }

    /// Long enough for something wrong to show itself.
    func aMoment() async throws { try await Task.sleep(for: .milliseconds(1200)) }
}
