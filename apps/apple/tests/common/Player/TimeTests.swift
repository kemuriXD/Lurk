import AVFoundation
import Testing

@testable import LurkApple

extension LurkPlayerTests {
    /// The distance from live.
    @MainActor
    final class Time: PlayerStage {
        @Test func theDelayIsTheClockMinusTheDateOnScreen() async throws {
            var readings: [Date] = []
            clock = {
                readings.append(Date())
                return readings[readings.count - 1]
            }
            let goesOnAir = Date().timeIntervalSince1970
            try await loadAndPlay(1)
            try await until("a delay") { self.engine.delays.count > 1 }
            player.unload()

            #expect(engine.delays.count == readings.count && engine.playheads.count == readings.count)
            for ((delay, playhead), reading) in zip(zip(engine.delays, engine.playheads), readings) {
                #expect(delay.id == 1 && playhead.id == 1)
                let shown = Double(playhead.epochMillis) / 1000
                // A playhead is told in whole milliseconds.
                #expect(abs(reading.timeIntervalSince1970 - shown - delay.seconds) < 0.002)
                // It starts three pieces, six seconds, from the end of a playlist that ends now. However long loading
                // takes, it is never nearer to live than that, nor at a piece from before.
                #expect(delay.seconds > 5.5)
                #expect(shown > goesOnAir - 6.5)
            }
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

        /// Of two in a row AVPlayer breaks the first one off, which is no refusal.
        @Test(arguments: [1, 2]) func jumpsToLiveThatGetThereAreNotRefused(times: Int) async throws {
            try await loadAndPlay(1)
            player.pause()
            try await Task.sleep(for: .seconds(3))
            for _ in 0..<times { player.seekToLive() }
            let stream = try #require(player.current)
            try await until("there") { stream.dateOnScreen != nil }
            try await aMoment()
            #expect(engine.refusals.isEmpty)
            player.unload()
        }

        /// Each jump to live lands somewhere else. Chat and the next pause count on this one.
        ///
        /// Looked at before it plays, because how long that takes to start is up to the machine. And in the time of the
        /// stream: the dates of the made-up one skip 0.2 s from one piece to the next.
        @Test func aJumpBehindLiveIsExact() async throws {
            try await loadAndPlay(1)
            let stream = try #require(player.current)
            // Not where AVPlayer starts by itself.
            let place = Date().timeIntervalSince(try #require(stream.item.currentDate())) + 1.3
            for _ in 1...3 {
                player.pause()
                try await Task.sleep(for: .seconds(2.5))
                let asked = Date()
                let behind = asked.timeIntervalSince(try #require(stream.item.currentDate()))
                // A little further on, for the time until the picture moves.
                let goal = stream.item.currentTime().seconds + behind - place + 0.2
                clock = { asked }
                player.seekBehindLive(seconds: place)
                clock = Date.init
                try await until("there") { stream.dateOnScreen != nil }
                let there = stream.item.currentTime().seconds
                #expect(abs(there - goal) < 0.05, "\(there - goal) s off")

                player.play()
                try await until("moves") { stream.item.currentTime().seconds > there + 0.1 }
            }
            #expect(engine.refusals.isEmpty)
            player.unload()
        }

        @Test func aPlaceThatIsNotThereYetIsLive() async throws {
            try await loadAndPlay(1)
            let stream = try #require(player.current)
            player.pause()
            player.seekBehindLive(seconds: -100)
            player.play()
            try await until("plays") { stream.player.timeControlStatus == .playing }
            #expect(engine.refusals.isEmpty)
            player.unload()
        }

        /// Nothing of where it was paused is to be seen or heard, and it isn't a pause by the system.
        @Test func aPlayDuringAJumpWaitsUntilItIsThere() async throws {
            try await loadAndPlay(1)
            player.pause()
            try await Task.sleep(for: .seconds(3))
            let stream = try #require(player.current)
            let paused = stream.item.currentTime().seconds

            player.seekToLive()
            player.play()

            #expect(engine.states(of: 1).last == .BUFFERING)
            #expect(stream.player.rate == 0)
            try await until("plays") { self.engine.states(of: 1).last == .PLAYING }
            #expect(stream.item.currentTime().seconds > paused + 1.5)
            try await aMoment()
            #expect(engine.states(of: 1).last == .PLAYING)
            #expect(engine.states(of: 1).filter { $0 == .PAUSED }.count == 1)
            player.unload()
        }

        @Test func aPauseDuringThatJumpHolds() async throws {
            try await loadAndPlay(1)
            player.pause()
            player.seekToLive()
            player.play()
            player.pause()
            try await aMoment()

            #expect(engine.states(of: 1).last == .PAUSED)
            #expect(player.current?.player.rate == 0)
            player.unload()
        }

        /// The core asks for more distance at each stall. AVPlayer took that for a jump back into what it had shown
        /// already, and on tvOS and iOS 18 it then said that it plays with nothing left to show, for good.
        @Test func aStallKeepsItsPlaceAndGetsMoreDistanceOnceItPlaysOn() async throws {
            engine.answersStall = { [weak self] in self?.player.setBehindLive(seconds: 7) }
            try await loadAndPlay(1)
            let item = try #require(player.current?.item)
            engine.channels[1]?.mood = .stuck
            try await until("a stall") { !self.engine.stalls.isEmpty }
            let place = item.currentTime().seconds
            for _ in 0..<20 {
                try await Task.sleep(for: .milliseconds(100))
                #expect(item.currentTime().seconds > place - 0.2)
            }
            #expect(engine.states(of: 1).last == .BUFFERING)

            engine.channels[1]?.mood = .onAir
            try await until("it plays on") { self.engine.states(of: 1).last == .PLAYING }
            try await until("the distance") { item.configuredTimeOffsetFromLive.seconds == 7 }
            // AVPlayer says that it plays before its clock runs, on a busy machine more than a second before.
            var earliest = place
            try await until("the picture moves on") {
                let time = item.currentTime().seconds
                earliest = min(earliest, time)
                return time > place
            }
            #expect(earliest == place)
            let moving = item.currentTime().seconds
            try await aMoment()
            try await until("it goes on moving") { item.currentTime().seconds > moving + 1 }
            #expect(engine.states(of: 1).last == .PLAYING)
            player.unload()
        }

        /// Told to stay further behind than it is, AVPlayer goes back for it, and some seconds are shown twice. That
        /// comes up when a channel gets going again bit by bit, and there is little to play after the stall.
        @Test func afterAStallNothingIsShownTwice() async throws {
            engine.answersStall = { [weak self] in self?.player.setBehindLive(seconds: 7) }
            try await loadAndPlay(1)
            let item = try #require(player.current?.item)
            engine.channels[1]?.mood = .stuck
            try await until("a stall") { !self.engine.stalls.isEmpty }
            let place = item.currentTime().seconds

            engine.channels[1]?.addPieces(2)
            var earliest = place
            try await until("a second of it") {
                let time = item.currentTime().seconds
                earliest = min(earliest, time)
                return time > place + 1
            }
            #expect(earliest == place)
            #expect(item.configuredTimeOffsetFromLive.seconds != 7)

            // The next jump takes it along.
            engine.channels[1]?.mood = .onAir
            player.seekToLive()
            #expect(item.configuredTimeOffsetFromLive.seconds == 7)
            try await until("it has jumped") { item.currentTime().seconds > place + 2 }
            try await untilItStays("it plays") { self.engine.states(of: 1).last == .PLAYING }
            player.unload()
        }

        @Test func onlyTheLastDistanceOfSeveralStallsCounts() async throws {
            let item = try await stalledItem()
            let own = item.configuredTimeOffsetFromLive
            for seconds in [7.0, 8, 9] { player.setBehindLive(seconds: seconds) }
            // Long enough for it to be that far behind live by itself.
            try await Task.sleep(for: .seconds(5))
            #expect(item.configuredTimeOffsetFromLive == own)

            var seen: [Double] = []
            engine.channels[1]?.mood = .onAir
            try await until("the distance") {
                let now = item.configuredTimeOffsetFromLive.seconds
                if item.configuredTimeOffsetFromLive != own, seen.last != now { seen.append(now) }
                return !seen.isEmpty
            }
            try await aMoment()
            #expect(seen == [9] && item.configuredTimeOffsetFromLive.seconds == 9)
            player.unload()
        }

        /// The core hands the distance over again with every load.
        @Test func aDistanceThatStillWaitsIsThereAfterANewLoad() async throws {
            _ = try await stalledItem()
            player.setBehindLive(seconds: 9)
            engine.channels[2] = await Broadcast()
            player.load(id: 2, address: Broadcast.address, play: true, behindLive: 9)
            #expect(player.current?.item.configuredTimeOffsetFromLive.seconds == 9)
            try await until("it plays") { self.engine.states(of: 2).last == .PLAYING }
            #expect(player.current?.item.configuredTimeOffsetFromLive.seconds == 9)
            player.unload()
        }

        @Test func aJumpToLiveDoesNotWaitWithTheDistance() async throws {
            let item = try await stalledItem()
            player.setBehindLive(seconds: 9)
            #expect(item.configuredTimeOffsetFromLive.seconds != 9)
            player.seekToLive()
            #expect(item.configuredTimeOffsetFromLive.seconds == 9)
            player.unload()
        }

        private func stalledItem() async throws -> AVPlayerItem {
            try await loadAndPlay(1)
            let item = try #require(player.current?.item)
            engine.channels[1]?.mood = .stuck
            try await until("a stall") { self.engine.states(of: 1).last == .BUFFERING }
            return item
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
    }
}
