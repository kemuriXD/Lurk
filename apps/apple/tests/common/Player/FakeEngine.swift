import Foundation
import LurkShared

@testable import LurkApple

/// Stands in for the core: hands out the playlists of made-up channels and writes down what the player reports.
final class FakeEngine: PlaybackEngine, @unchecked Sendable {
    typealias State = apple.ApplePlayerState

    /// What the core does about a stall.
    var answersStall: () -> Void = {}
    /// What the core does when the player may go on after an interruption.
    var onPlay: () -> Void = {}
    /// By load.
    var channels: [Int32: Broadcast] = [:]
    private(set) var states: [(id: Int32, state: State)] = []
    private(set) var stalls: [Int32] = []
    private(set) var refusals: [Int32] = []
    private(set) var playheads: [(id: Int32, epochMillis: Int64)] = []
    private(set) var delays: [(id: Int32, seconds: Double)] = []

    func playlist(id: Int32, address: String) async throws -> String? {
        try await channels[id]?.playlist(address)
    }

    func onState(id: Int32, state: State) {
        assert(Thread.isMainThread)
        states.append((id, state))
    }

    func onStall(id: Int32) {
        stalls.append(id)
        answersStall()
    }

    func onJumpRefused(id: Int32) { refusals.append(id) }
    func onPlayhead(id: Int32, epochMillis: Int64) { playheads.append((id, epochMillis)) }
    func onDelay(id: Int32, seconds: Double) { delays.append((id, seconds)) }

    func play() { onPlay() }

    func states(of id: Int32) -> [State] { states.filter { $0.id == id }.map(\.state) }
}
