import AVFoundation
import LurkShared
import OSLog
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

extension LurkPlayerTests {
    /// What is kept, for how long, and what is never written down.
    @MainActor
    final class Keeping: PlayerStage {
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

        /// Without a queue to tell someone on, system 27 ends the app at the first date range. Every Twitch playlist
        /// has one.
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
                !lines.contains { $0.contains("example") || $0.contains("sig=") || $0.contains("127.0.0.1") },
                "\(lines)")

            // Everything this process has logged since, the system's parts included. Only playlists count there:
            // AVPlayer loads the pieces by itself, and the system logs the address of one that is cancelled halfway.
            let store = try OSLogStore(scope: .currentProcessIdentifier)
            let entries = try store.getEntries(at: store.position(date: start)).map(\.composedMessage)
            #expect(entries.contains { $0.contains("load 2 failed") })
            #expect(!entries.contains { $0.contains(Broadcast.grant) })
        }
    }
}
