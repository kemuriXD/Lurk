import Foundation

/// A made-up channel that goes on air when it is made. Its playlists have the shape of recorded ones as the core hands
/// them over, with names, addresses and times that don't exist.
final class Broadcast: @unchecked Sendable {
    /// Stands for the grant in a real playlist address.
    static let grant = "sig=grant5f3a91"
    /// And for the one in the address of a piece.
    static let pieceGrant = "sig=piece77c0de"
    static let address = "lurkhls://playlists.example/channel/somechannel.m3u8?\(grant)"

    enum Mood {
        case onAir
        /// Playlists don't arrive until the mood changes.
        case silent
        /// The core can't get them.
        case unreachable
        /// The pieces so far were the last.
        case over
        /// No new pieces.
        case stuck
        /// Something arrives that isn't a playlist, such as the page of a hotel's Wi-Fi.
        case nonsense
        /// A video format that no Apple device plays.
        case unplayable
    }

    private let start = Date()
    private let pieces: String
    private let lock = NSLock()
    private var currentMood: Mood
    private var frozenAt: Int?

    init(_ mood: Mood = .onAir) async {
        currentMood = mood
        pieces = await PieceServer.shared.address()
    }

    var mood: Mood {
        get { lock.withLock { currentMood } }
        set {
            lock.withLock {
                currentMood = newValue
                frozenAt = newValue == .stuck || newValue == .over ? count : nil
            }
        }
    }

    /// More pieces while it is `stuck`, as when a channel gets going again bit by bit.
    func addPieces(_ more: Int) { lock.withLock { frozenAt = frozenAt.map { min(12, $0 + more) } } }

    func playlist(_ address: String) async throws -> String? {
        while mood == .silent { try await Task.sleep(for: .milliseconds(20)) }
        if mood == .unreachable { return nil }
        if mood == .nonsense { return "<html>Welcome</html>" }
        guard address.contains("/channel/") else { return media }
        guard mood == .unplayable else { return multivariant }
        return multivariant.replacingOccurrences(of: "avc1.4D401F,mp4a.40.2", with: "xxxx.1.2")
    }

    /// Six pieces to begin with and one more every two seconds, up to the twelve there are.
    private var count: Int { min(12, 6 + Int(Date().timeIntervalSince(start) / 2)) }

    private let multivariant = """
        #EXTM3U
        #EXT-X-SESSION-DATA:DATA-ID="NODE",VALUE="video-edge.example"
        #EXT-X-MEDIA:TYPE=VIDEO,GROUP-ID="720p60",NAME="720p60",AUTOSELECT=YES,DEFAULT=YES
        #EXT-X-STREAM-INF:BANDWIDTH=3422999,RESOLUTION=1280x720,CODECS="avc1.4D401F,mp4a.40.2",VIDEO="720p60",\
        FRAME-RATE=60.000
        lurkhls://playlists.example/v1/playlist/720p60.m3u8?\(grant)

        """

    private var media: String {
        let last = lock.withLock { frozenAt } ?? count
        let first = last - 6
        let dates = ISO8601DateFormatter()
        dates.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        let source = dates.string(from: start.addingTimeInterval(-12))
        var lines = [
            "#EXTM3U", "#EXT-X-VERSION:3", "#EXT-X-TARGETDURATION:2", "#EXT-X-MEDIA-SEQUENCE:\(1000 + first)",
            "#EXT-X-TWITCH-LIVE-SEQUENCE:\(1000 + first)", "#EXT-X-TWITCH-ELAPSED-SECS:600.000",
            "#EXT-X-DATERANGE:ID=\"source-1\",CLASS=\"twitch-stream-source\",START-DATE=\"\(source)\",END-ON-NEXT=YES",
        ]
        for number in first..<last {
            lines += [
                "#EXT-X-PROGRAM-DATE-TIME:" + dates.string(from: start.addingTimeInterval(Double(number) * 2 - 12)),
                "#EXTINF:2.000,live",
                "\(pieces)/piece\(number).ts?\(Self.pieceGrant)",
            ]
        }
        if mood == .over { lines.append("#EXT-X-ENDLIST") }
        return lines.joined(separator: "\n") + "\n"
    }
}
