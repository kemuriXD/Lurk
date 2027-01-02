import Foundation
import LurkShared

/// One row of chat, copied from the core once so that drawing it asks the core nothing. No enum crosses over: each one
/// would stay in memory for good (KT-92451), and chat has rows by the hundred thousand.
struct ChatRowModel: Identifiable {
    let id: String
    /// A quiet line about the chat itself. `heading` is all of it.
    let isLine: Bool
    let sentAt: Date?
    let author: ChatAuthorModel?
    var pieces: [ChatPieceModel]
    let heading: String?
    /// Set when the row is to stand out.
    let style: ChatStyle?
    let reply: ChatReplyModel?
    let deleted: Bool
    /// The message takes the colour of the name.
    let action: Bool
    /// What a tap hands on. Views don't read it.
    let row: Lurk.feature.chat.ChatRow

    init(_ row: Lurk.feature.chat.ChatRow) {
        id = row.id
        isLine = apple.isLine(row: row)
        sentAt = row.sentAt.map { Date(timeIntervalSince1970: Double($0.toEpochMilliseconds()) / 1000) }
        author = row.author.map(ChatAuthorModel.init)
        pieces = row.pieces.map(ChatPieceModel.init)
        heading = row.heading
        style = apple.highlightOf(row: row).flatMap(ChatStyle.init)
        reply = row.reply.map { ChatReplyModel(name: $0.name, text: $0.text) }
        deleted = row.deleted
        action = row.action
        self.row = row
    }

    /// What turns off rows like this one. nil when nothing does.
    var highlight: ChatSwitch? { apple.switchOf(row: row).flatMap(ChatSwitch.init) }
}

/// Why a row stands out. The names are those of the core's `HighlightType`.
enum ChatStyle: String, CaseIterable {
    case twitchSub = "TWITCH_SUB"
    case twitchAnnouncement = "TWITCH_ANNOUNCEMENT"
    case twitchRaid = "TWITCH_RAID"
    case twitchCharity = "TWITCH_CHARITY"
    case twitchWatchStreak = "TWITCH_WATCH_STREAK"
    case twitchModAnniversary = "TWITCH_MOD_ANNIVERSARY"
    case twitchSharedChat = "TWITCH_SHARED_CHAT"
    case kickSub = "KICK_SUB"
    case kicksGift = "KICKS_GIFT"
    case kickHost = "KICK_HOST"
    case kickChatMoving = "KICK_CHAT_MOVING"
    case kickReward = "KICK_REWARD"
    case twitchCheer = "TWITCH_CHEER"
    case channelPointsHighlight = "CHANNEL_POINTS_HIGHLIGHT"
    case messageEffect = "MESSAGE_EFFECT"
    case gigantifiedEmote = "GIGANTIFIED_EMOTE"
    case mention = "MENTION"
    case firstMessage = "FIRST_MESSAGE"
    case subOnlyMode = "SUB_ONLY_MODE"
    case kickPinned = "KICK_PINNED"
}

struct ChatReplyModel: Equatable {
    let name: String?
    let text: String?
}

/// One colour for each theme, as 0xAARRGGBB.
struct ChatColorModel: Equatable {
    let onDark: UInt32
    let onLight: UInt32

    init(_ color: Lurk.feature.chat.ChatColor) {
        onDark = UInt32(bitPattern: color.onDark)
        onLight = UInt32(bitPattern: color.onLight)
    }
}

struct ChatAuthorModel {
    let id: String
    /// Where their own channel is found.
    let channel: String
    let name: String
    let color: ChatColorModel
    let badges: [ChatBadgeModel]
    /// The pattern 7TV draws the name with, in place of `color`.
    let paint: ChatPaintModel?
    /// What the core is asked with. Views don't read it.
    let author: Lurk.feature.chat.ChatAuthor

    init(_ author: Lurk.feature.chat.ChatAuthor) {
        self.author = author
        id = author.id
        channel = author.channelLogin
        name = author.name
        color = ChatColorModel(author.color)
        badges = author.badges.map {
            ChatBadgeModel(id: $0.id, title: $0.title, picture: $0.picture.map(ChatPictureModel.init))
        }
        paint = author.paint.map(ChatPaintModel.init)
    }
}

struct ChatBadgeModel {
    let id: String
    let title: String?
    let picture: ChatPictureModel?
}

/// `width` and `height` are in points at the usual text size. The same picture in several sizes, smallest first.
struct ChatPictureModel: Equatable {
    struct Size: Equatable {
        let scale: Int
        let url: String
    }

    let width: Int
    let height: Int
    let sizes: [Size]

    init(_ picture: Lurk.feature.chat.ChatPicture) {
        width = Int(picture.width)
        height = Int(picture.height)
        sizes = picture.images.map { Size(scale: Int($0.scale), url: $0.url) }
    }

    /// The smallest that is sharp at `scale` pixels to a point.
    func url(scale: Double) -> URL? {
        (sizes.first { Double($0.scale) >= scale } ?? sizes.last).flatMap { URL(string: $0.url) }
    }
}

struct ChatPaintModel: Equatable {
    /// The names are those of the core's `PaintFunction`.
    enum Kind: String, CaseIterable {
        case linear = "LINEAR_GRADIENT"
        case radial = "RADIAL_GRADIENT"
        case picture = "URL"
    }

    struct Stop: Equatable {
        let at: Double
        let argb: UInt32
    }

    struct Shadow: Equatable {
        let right: Double
        let down: Double
        let radius: Double
        let argb: UInt32
    }

    /// Nil for a kind this app doesn't know: the name keeps its colour then.
    let kind: Kind?
    let angle: Int
    let repeats: Bool
    let stops: [Stop]
    let pictureUrl: String?
    let shadows: [Shadow]

    init(_ paint: Lurk.core.model.Paint) {
        kind = Kind(rawValue: apple.functionOf(paint: paint))
        angle = Int(paint.angle)
        repeats = paint.`repeat`
        stops = paint.stops.map { Stop(at: Double($0.at), argb: UInt32(bitPattern: $0.argb)) }
        pictureUrl = paint.imageUrl
        shadows = paint.shadows.map {
            Shadow(
                right: Double($0.xOffset), down: Double($0.yOffset), radius: Double($0.radius),
                argb: UInt32(bitPattern: $0.argb)
            )
        }
    }
}

/// A piece of a message, in reading order. Spaces are part of the text around them.
enum ChatPieceModel {
    case text(String)
    /// A name with its @. `isMe` is the signed-in person's own.
    case mention(String, login: String, isMe: Bool)
    case link(String, url: String)
    case emote(ChatEmoteModel)
    case cheer(String, bits: Int, picture: ChatPictureModel?, color: ChatColorModel?)

    init(_ piece: any Lurk.feature.chat.ChatPiece) {
        switch piece.sealedType() {
        case let .text(piece):
            self = .text(piece.value.text)
        case let .mention(piece):
            self = .mention(piece.value.text, login: piece.value.login, isMe: piece.value.isSelf)
        case let .link(piece):
            self = .link(piece.value.text, url: piece.value.url)
        case let .emote(piece):
            self = .emote(ChatEmoteModel(piece.value))
        case let .cheer(piece):
            let cheer = piece.value
            self = .cheer(
                cheer.text, bits: Int(cheer.bits), picture: cheer.picture.map(ChatPictureModel.init),
                color: cheer.color.map(ChatColorModel.init)
            )
        }
    }
}

struct ChatEmoteModel {
    let id: String
    let name: String
    /// The core's names, such as "SEVENTV" and "CHANNEL".
    var provider: String
    var scope: String
    let picture: ChatPictureModel
    let animated: Bool
    /// Drawn on top of it, in order, each centred.
    let overlays: [ChatEmoteModel]
    /// FrankerFaceZ's own bits.
    var effects: Int
    /// Blurred until it is asked for, unless the viewer chose otherwise.
    let flagged: Bool
    /// Kept still until it is asked for.
    let flashing: Bool
    let unlisted: Bool

    init(_ emote: Lurk.feature.chat.ChatPiece.Emote) {
        id = emote.id
        name = emote.name
        provider = apple.providerOf(emote: emote)
        scope = apple.scopeOf(emote: emote)
        picture = ChatPictureModel(emote.picture)
        animated = emote.animated
        overlays = emote.overlays.map(ChatEmoteModel.init)
        effects = Int(apple.effectsOf(emote: emote))
        flagged = emote.flagged
        flashing = emote.flashing
        unlisted = emote.unlisted
    }
}

/// Keeps the copies of the rows that are in the list, so that each row is copied once however often the list comes.
struct ChatRows {
    private(set) var models: [ChatRowModel] = []

    /// How many of `rows` were new or had changed.
    @discardableResult
    mutating func show(_ rows: [Lurk.feature.chat.ChatRow]) -> Int {
        var copied = 0
        let known = Dictionary(models.map { (ObjectIdentifier($0.row), $0) }, uniquingKeysWith: { first, _ in first })
        models = rows.map { row in
            if let model = known[ObjectIdentifier(row)] { return model }
            copied += 1
            return ChatRowModel(row)
        }
        return copied
    }
}
