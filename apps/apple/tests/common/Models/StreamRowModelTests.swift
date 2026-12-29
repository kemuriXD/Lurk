import Foundation
import LurkShared
import Testing

@testable import LurkApple

struct StreamRowModelTests {
    @Test func holdsWhatARowDraws() {
        let row = StreamRowModel(sampleStream("MapleRoute", kick: true, picture: "https://pictures.example/a.jpg"))
        #expect(row.id == "KICK:mapleroute")
        #expect(row.name == "MapleRoute")
        #expect(row.title == "Building a lighthouse, block by block")
        #expect(row.category == "Sandbox Worlds")
        #expect(row.viewers == "8.4K")
        #expect(row.service == .kick)
        #expect(row.picture?.absoluteString == "https://pictures.example/a.jpg")
    }

    @Test func knowsWhoseChannelItIsAndSinceWhen() {
        let start = Date(timeIntervalSince1970: 1_800_000_000)
        let row = StreamRowModel(sampleStream(startedAt: start, avatar: "https://pictures.example/face.jpg"))
        #expect(row.startedAt == start)
        #expect(row.avatar?.absoluteString == "https://pictures.example/face.jpg")
        #expect(StreamRowModel(sampleStream(avatar: "")).avatar == nil)
    }

    @Test func isReadOutAsOneSentence() {
        let row = StreamRowModel(sampleStream("MapleRoute", kick: true))
        #expect(row.spoken == "MapleRoute, Kick, Sandbox Worlds, 8,400 viewers, Building a lighthouse, block by block")
    }

    @Test func leavesOutWhatAChannelHasNot() {
        let row = StreamRowModel(sampleStream(title: "", category: nil, viewers: 0, picture: ""))
        #expect(row.spoken == "PixelHarbor, Twitch, 0 viewers")
        #expect(row.picture == nil)
    }
}
