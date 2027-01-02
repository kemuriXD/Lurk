#if DEBUG
    import Foundation
    import LurkShared
    import UIKit
    import UniformTypeIdentifiers

    /// Rows of a chat that nobody wrote, as the core would hand them over.
    enum SampleChat {
        typealias Chat = Lurk.feature.chat
        typealias Row = Chat.ChatRow
        typealias Piece = any Chat.ChatPiece
        typealias Style = Lurk.core.model.HighlightType

        struct Person {
            let name: String
            let onDark: UInt32
            let onLight: UInt32
            var badges: [String] = []
            /// What the first badge stands for.
            var role: String?
            var paint: Lurk.core.model.Paint?
        }

        static let pinto = Person(name: "pinto", onDark: 0xFF7B_B5E8, onLight: 0xFF40_6785, badges: ["ball"])
        static let dashh = Person(name: "dashh", onDark: 0xFFFF_8A8A, onLight: 0xFF85_4848)
        static let maple = Person(name: "maple_", onDark: 0xFF9B_DB87, onLight: 0xFF51_7448, badges: ["crown"])
        static let june = Person(name: "oddly_june", onDark: 0xFFB7_A3FF, onLight: 0xFF60_5685, badges: ["moon"])
        static let tofu = Person(name: "tofu", onDark: 0xFFF2_D06B, onLight: 0xFF7E_6C38)
        static let bram = Person(name: "bram", onDark: 0xFFF5_A872, onLight: 0xFF7F_573B, badges: ["ball"])
        static let wren = Person(name: "wren", onDark: 0xFFC6_E377, onLight: 0xFF67_763E, badges: ["gem"])
        static let softserve = Person(name: "softserve", onDark: 0xFF7F_DEB0, onLight: 0xFF42_745C, badges: ["sword"])
        static let everybody = [pinto, dashh, maple, june, tofu, bram, wren, softserve]

        // MARK: Pieces

        static func text(_ text: String) -> Piece { Chat.ChatPiece.Text(text: text) }
        static func me(_ text: String) -> Piece { Chat.ChatPiece.Mention(text: text, login: "you", isSelf: true) }

        static func mention(_ name: String) -> Piece {
            Chat.ChatPiece.Mention(text: "@\(name)", login: name, isSelf: false)
        }

        static func link(_ text: String) -> Piece { Chat.ChatPiece.Link(text: text, url: "https://\(text)") }

        /// Its name says what it shows: see `SampleFiles`.
        static func emote(
            _ name: String, width: Int = 28, height: Int = 28, over: [Chat.ChatPiece.Emote] = [],
            flagged: Bool = false, flashing: Bool = false,
            unlisted: Bool = false
        ) -> Chat.ChatPiece.Emote {
            Chat.ChatPiece.Emote(
                id: name, name: name, provider: .SEVENTV, scope: .CHANNEL, picture: picture(name, width, height),
                animated: true, overlays: over, effects: [], flagged: flagged, flashing: flashing,
                unlisted: unlisted)
        }

        static func cheer(_ bits: Int32) -> Piece {
            let purple = colour(0xFF9C_3EE8, 0xFF9C_3EE8)
            return Chat.ChatPiece.Cheer(
                text: "Cheer\(bits)", bits: bits, picture: picture("gem-4", 28, 28), color: purple)
        }

        private static func picture(_ name: String, _ width: Int, _ height: Int) -> Chat.ChatPicture {
            let address = "https://emotes.example/\(width)x\(height)"
            return Chat.ChatPicture(
                width: Int32(width), height: Int32(height),
                images: [1, 2, 3, 4].map {
                    Lurk.core.model.EmoteImage(scale: $0, url: "\(address)/\($0)/\(name)")
                })
        }

        private static func colour(_ onDark: UInt32, _ onLight: UInt32) -> Chat.ChatColor {
            Chat.ChatColor(onDark: Int32(bitPattern: onDark), onLight: Int32(bitPattern: onLight))
        }

        // MARK: The whole chat

        static func state(
            _ rows: [Row], _ connection: Chat.ChatConnection = .CONNECTED, notices: [any Chat.ChatNotice] = [],
            rules: Chat.ChatRules = noRules, sevenTvFails: Bool = false, login: String = "somechannel"
        ) -> Chat.ChatUiState {
            let trouble = sevenTvFails ? Chat.ChatSevenTvTrouble(announced: false, message: nil) : nil
            return Chat.ChatUiState(
                channel: Lurk.core.model.ChannelRef(platform: .TWITCH, login: login), rows: rows, notices: notices,
                connection: connection, rules: rules, atLive: true,
                emotes: Chat.ChatEmotes(sources: [], sevenTvTrouble: trouble))
        }

        static let noRules = Chat.ChatRules(
            slowSeconds: 0, followersOnlyMinutes: nil, emotesOnly: false, subscribersOnly: false)

        static func time(_ seconds: Double) -> ExportedKotlinPackages.kotlin.time.Instant {
            ExportedKotlinPackages.kotlin.time.Instant.Companion.shared
                .fromEpochMilliseconds(epochMilliseconds: Int64(seconds * 1000))
        }

        static func pin(_ row: Row, by name: String? = "softserve") -> any Chat.ChatNotice {
            Chat.ChatNotice.Pin(id: "pin:\(row.id)", row: row, by: name, paid: false, endsAt: nil)
        }

        static func poll(
            _ title: String, _ shares: [(String, Int32?)], isOver: Bool = false, endsAt: Double? = nil
        ) -> any Chat.ChatNotice {
            let most = shares.compactMap(\.1).max()
            return Chat.ChatNotice.Poll(
                id: "poll", title: title,
                choices: shares.map {
                    Chat.ChatPollChoice(
                        id: $0.0, title: $0.0, votes: $0.1, percent: $0.1, won: isOver && $0.1 == most)
                }, isOver: isOver, endsAt: endsAt.map(time))
        }

        static func prediction(
            _ title: String, _ shares: [(String, Int32?)], _ state: Lurk.core.model.PredictionState = .OPEN,
            endsAt: Double? = nil
        ) -> any Chat.ChatNotice {
            Chat.ChatNotice.Prediction(
                id: "prediction", title: title,
                outcomes: shares.map {
                    Chat.ChatOutcome(id: $0.0, title: $0.0, points: nil, people: nil, percent: $0.1, won: false)
                }, state: state, endsAt: endsAt.map(time))
        }

        static func train(level: Int32, percent: Int32, endsAt: Double? = nil) -> any Chat.ChatNotice {
            Chat.ChatNotice.HypeTrain(id: "train", level: level, percent: percent, endsAt: endsAt.map(time))
        }

        // MARK: Somebody in it

        static func person(
            _ person: Person, _ rows: [Row] = [], picture: String? = nil, isHidden: Bool = false,
            history: Chat.ChatHistory? = nil
        ) -> Chat.ChatPerson {
            Chat.ChatPerson(
                author: author(person), channel: Lurk.core.model.ChannelRef(platform: .TWITCH, login: person.name),
                pictureUrl: picture, rows: rows, hidden: isHidden, history: history)
        }

        /// `days` are the starts of days and what was written on them.
        static func history(
            _ state: Chat.ChatHistoryState = .READY, _ days: [(Double, [Row])] = [], search: String = "",
            hasMore: Bool = false, isLoadingMore: Bool = false, moreFailed: Bool = false
        ) -> Chat.ChatHistory {
            Chat.ChatHistory(
                state: state, website: "https://archive.example/somechannel",
                days: days.map { Chat.ChatDay(start: time($0.0), rows: $0.1) }, search: search, hasMore: hasMore,
                loadingMore: isLoadingMore, moreFailed: moreFailed)
        }

        // MARK: Rows

        static func row(
            _ id: String, _ person: Person?, _ pieces: [Piece] = [], heading: String? = nil, style: Style? = nil,
            reply: (String, String)? = nil, deleted: Bool = false, action: Bool = false, isLine: Bool = false,
            minute: Int = 0
        ) -> Row {
            Row(
                id: id, kind: isLine ? .LINE : .MESSAGE, sentAt: time(1_800_000_000 + Double(minute) * 60),
                author: person.map(author), pieces: pieces,
                heading: heading, highlight: style, reply: reply.map { Chat.ChatReply(name: $0.0, text: $0.1) },
                deleted: deleted, action: action)
        }

        static func author(_ person: Person) -> Chat.ChatAuthor {
            Chat.ChatAuthor(
                id: person.name, login: person.name, name: person.name, color: colour(person.onDark, person.onLight),
                badges: person.badges.enumerated().map { index, name in
                    Chat.ChatBadge(
                        id: index == 0 ? person.role ?? name : name, title: name, picture: picture(name, 18, 18))
                },
                paint: person.paint, channelLogin: person.name)
        }

        /// Messages as they come in, the same ones in every run.
        struct Stream {
            private var written = 0
            private var chance = 7
            private let emotes: [String]

            /// `emotes` are the names of files in `SampleFiles.folder`. Without any they are made up.
            init(emotes: [String] = []) {
                let own = [
                    "ball-12", "crown-20", "moon-8", "gem-30", "sword", "ball-24",
                ]
                self.emotes = emotes.isEmpty ? own : emotes
            }

            private mutating func roll(_ sides: Int) -> Int {
                chance = (chance &* 1_103_515_245 &+ 12345) & 0x7FFF_FFFF
                return chance >> 8 % sides
            }

            private static let words = [
                "that was close", "keeper had no chance", "what a pass", "is this the last round of the cup?",
                "top corner", "he always does that", "no way", "first time here, hello everybody",
                "second half is going to be better", "I missed the start, what happened?", "great save",
                "let him cook",
            ]

            mutating func next() -> Row {
                written += 1
                let person = everybody[roll(everybody.count)]
                var pieces: [Piece] = []
                if roll(4) != 0 { pieces.append(text(Self.words[roll(Self.words.count)] + " ")) }
                if roll(12) == 0 { pieces += [mention(everybody[roll(everybody.count)].name), text(" ")] }
                if roll(30) == 0 { pieces += [link("lurk.example/\(written)"), text(" ")] }
                let count = pieces.isEmpty ? 1 + roll(3) : roll(3)
                for index in 0..<count {
                    if index > 0 { pieces.append(text(" ")) }
                    pieces.append(emote(emotes[roll(emotes.count)]))
                }
                let isSub = roll(40) == 0
                return row(
                    "m\(written)", person, pieces, heading: isSub ? "\(person.name) subscribed for 12 months" : nil,
                    style: isSub ? .TWITCH_SUB : nil,
                    reply: roll(25) == 0 ? ("pinto", "first time here, is this the last round of the cup?") : nil)
            }

            mutating func next(_ count: Int) -> [Row] { (0..<count).map { _ in next() } }
        }
    }

    extension ChatRowModel {
        /// The same with FrankerFaceZ effects on its emotes. No set of them can be handed to the core from here.
        func with(_ effects: EmoteEffects) -> ChatRowModel {
            var row = self
            row.pieces = pieces.map { piece in
                guard case var .emote(emote) = piece else { return piece }
                emote.effects = effects.rawValue
                return .emote(emote)
            }
            return row
        }
    }

    /// The files of made-up emotes and badges. "ball-12" is a ball in 12 pictures that rolls by, "gem" stands still.
    enum SampleFiles {
        /// Where files with real emotes are, for a run that measures. Their names are the names of the emotes.
        static let folder = ProcessInfo.processInfo.environment["LURK_EMOTES"].map { URL(fileURLWithPath: $0) }

        static func names() -> [String] {
            let files = folder.flatMap { try? FileManager.default.contentsOfDirectory(atPath: $0.path) } ?? []
            return files.filter { $0.hasSuffix(".webp") || $0.hasSuffix(".gif") }.sorted()
        }

        /// Moves the emotes of a chat that nobody wrote.
        @MainActor
        static func clock() -> EmoteClock {
            let folder = FileManager.default.temporaryDirectory.appending(path: "sample-emotes")
            let store = EmoteStore(files: EmoteFiles(folder: folder) { try data($0) })
            return EmoteClock(store: store, reduceMotion: UIAccessibility.isReduceMotionEnabled)
        }

        static func data(_ url: URL) throws -> Data {
            let name = url.lastPathComponent
            if let folder, let data = try? Data(contentsOf: folder.appending(path: name)) { return data }
            let parts = url.pathComponents
            let sides = parts.dropLast(2).last?.split(separator: "x").compactMap { Int($0) } ?? []
            guard sides.count == 2, let scale = parts.dropLast().last.flatMap({ Int($0) }) else {
                throw URLError(.badURL)
            }
            let kind = name.split(separator: "-")
            let count = kind.count > 1 ? Int(kind[1]) ?? 1 : 1
            return try file(String(kind[0]), CGSize(width: sides[0] * scale, height: sides[1] * scale), count)
        }

        private static func file(_ kind: String, _ size: CGSize, _ count: Int) throws -> Data {
            let data = NSMutableData()
            let type = (count > 1 ? UTType.gif : .png).identifier as CFString
            guard let file = CGImageDestinationCreateWithData(data, type, count, nil) else {
                throw URLError(.cannotDecodeContentData)
            }
            let facts = [kCGImagePropertyGIFDictionary: [kCGImagePropertyGIFUnclampedDelayTime: 0.05]] as CFDictionary
            for index in 0..<count {
                if let picture = picture(kind, size, Double(index) / Double(count)) {
                    CGImageDestinationAddImage(file, picture, facts)
                }
            }
            CGImageDestinationFinalize(file)
            return data as Data
        }

        private static func picture(_ kind: String, _ size: CGSize, _ moment: Double) -> CGImage? {
            let context = CGContext.clear(width: Int(size.width), height: Int(size.height))
            let box = CGRect(origin: .zero, size: size).insetBy(dx: size.width * 0.06, dy: size.height * 0.06)
            let colours: [String: UInt32] = [
                "ball": 0xFFF2_B23A, "crown": 0xFF22_8FD6, "moon": 0xFF9A_5FE0, "gem": 0xFFE8_3CC4,
                "sword": 0xFF2F_B56A,
            ]
            context?.setFillColor(ChatColours.colour(colours[kind] ?? 0xFF80_8080))
            let round = ["ball", "moon"].contains(kind)
            let corner = round ? min(box.width, box.height) / 2 : size.height * 0.15
            context?.addPath(CGPath(roundedRect: box, cornerWidth: corner, cornerHeight: corner, transform: nil))
            context?.fillPath()
            context?.setFillColor(CGColor(gray: 1, alpha: 0.9))
            let side = size.height * 0.3
            let left = box.minX + (box.width - side) * moment
            context?.fillEllipse(in: CGRect(x: left, y: size.height * 0.5, width: side, height: side))
            return context?.makeImage()
        }
    }
#endif
