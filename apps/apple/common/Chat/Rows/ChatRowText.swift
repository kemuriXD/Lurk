import CoreText
import UIKit

/// What a tap in a row can mean.
enum ChatHit {
    case person(ChatAuthorModel)
    case mention(String)
    case link(URL)
    case emote(ChatEmoteModel)
}

/// Carries a Swift value in an attributed text.
final class Carried<Value> {
    let value: Value

    init(_ value: Value) {
        self.value = value
    }
}

extension NSAttributedString.Key {
    /// A `Carried<ChatSpot>`, on a single character as wide as the picture.
    static let chatSpot = NSAttributedString.Key("chatSpot")
    /// A `Carried<ChatHit>`.
    static let chatHit = NSAttributedString.Key("chatHit")
    /// On a name with a pattern.
    static let chatPaint = NSAttributedString.Key("chatPaint")
    /// On the viewer's own name.
    static let chatBox = NSAttributedString.Key("chatBox")

    fileprivate static let room = NSAttributedString.Key(kCTRunDelegateAttributeName as String)
    fileprivate static let paragraph = NSAttributedString.Key(kCTParagraphStyleAttributeName as String)
    fileprivate static let colour = NSAttributedString.Key(kCTForegroundColorAttributeName as String)
}

/// Puts a message together as one text. Pictures are characters with a width and a height.
struct ChatRowText {
    let tools: ChatTools
    /// The widest a picture may be.
    let room: CGFloat
    private let out = NSMutableAttributedString()

    init(_ tools: ChatTools, room: CGFloat) {
        self.tools = tools
        self.room = room
    }

    static func plain(_ text: String, _ font: UIFont, _ colour: CGColor) -> NSAttributedString {
        NSAttributedString(string: text, attributes: [.font: font, .colour: colour])
    }

    func message(_ row: ChatRowModel) -> NSAttributedString {
        if tools.look.showsTimes, let sentAt = row.sentAt {
            out.append(Self.plain(tools.clock(sentAt), tools.time, tools.colours.quiet))
            space()
        }
        if let author = row.author, tools.look.showsNames {
            for badge in author.badges { add(badge) }
            add(author)
        }
        if row.deleted {
            out.append(Self.plain("Message deleted", tools.text, tools.colours.quiet))
        }
        let colour = row.author.flatMap { row.action ? tools.colours.colour($0.color) : nil } ?? tools.colours.text
        for piece in row.pieces { add(piece, colour) }
        out.addAttribute(.paragraph, value: Self.leftToRight, range: NSRange(location: 0, length: out.length))
        return out
    }

    /// The name stays in front of a message that is written from right to left.
    private static let leftToRight: CTParagraphStyle = {
        var way = CTWritingDirection.leftToRight
        return withUnsafePointer(to: &way) { way in
            let setting = CTParagraphStyleSetting(
                spec: .baseWritingDirection, valueSize: MemoryLayout<CTWritingDirection>.size, value: way)
            return CTParagraphStyleCreate([setting], 1)
        }
    }()

    private func space() { out.append(Self.plain(" ", tools.text, tools.colours.text)) }

    private func add(_ badge: ChatBadgeModel) {
        let size = CGSize(width: tools.badge, height: tools.badge)
        guard let picture = badge.picture?.spot(size, tools) else { return }
        add(ChatSpot(size: size, pictures: [picture]), hit: nil)
        space()
    }

    private func add(_ author: ChatAuthorModel) {
        var look: [NSAttributedString.Key: Any] = [
            .font: tools.name, .colour: tools.colours.colour(author.color), .chatHit: Carried(ChatHit.person(author)),
        ]
        if author.paint?.kind != nil { look[.chatPaint] = true }
        out.append(NSAttributedString(string: author.name, attributes: look))
        space()
    }

    private func add(_ piece: ChatPieceModel, _ colour: CGColor) {
        switch piece {
        case let .text(text):
            out.append(Self.plain(text, tools.text, colour))
        case let .mention(text, login, isMe):
            add(mention: text, login: login, isMe: isMe, colour)
        case let .link(text, url):
            var look: [NSAttributedString.Key: Any] = [.font: tools.text, .colour: tools.colours.link]
            if let url = URL(string: url), ["http", "https"].contains(url.scheme?.lowercased()) {
                look[.chatHit] = Carried(ChatHit.link(url))
            }
            out.append(NSAttributedString(string: text, attributes: look))
        case let .emote(emote):
            add(emote, colour)
        case let .cheer(text, bits, picture, own):
            let colour = own.map(tools.colours.colour) ?? colour
            let size = CGSize(width: 28 * tools.emote, height: 28 * tools.emote)
            guard let picture = picture?.spot(size, tools) else {
                return out.append(Self.plain(text, tools.name, colour))
            }
            add(ChatSpot(size: size, pictures: [picture]), hit: nil)
            out.append(Self.plain(" \(bits)", tools.name, colour))
        }
    }

    private func add(mention text: String, login: String, isMe: Bool, _ colour: CGColor) {
        var look: [NSAttributedString.Key: Any] = [
            .font: tools.name, .colour: isMe ? tools.colours.myName : colour,
            .chatHit: Carried(ChatHit.mention(login)),
        ]
        if isMe { look[.chatBox] = true }
        let edge = isMe ? gap(CGSize(width: tools.boxPad, height: 0), look) : NSAttributedString()
        out.append(edge)
        out.append(NSAttributedString(string: text, attributes: look))
        out.append(edge)
    }

    private func add(_ emote: ChatEmoteModel, _ colour: CGColor) {
        guard let spot = emote.spot(tools, room: room) else {
            return out.append(Self.plain(emote.name, tools.text, colour))
        }
        if EmoteEffects(rawValue: emote.effects).contains(.noSpace), out.string.hasSuffix(" ") {
            out.deleteCharacters(in: NSRange(location: out.length - 1, length: 1))
        }
        add(spot, hit: .emote(emote))
        #if !os(tvOS)
            if emote.isBlurred(tools.look) {
                space()
                let words = NSMutableAttributedString(
                    attributedString: Self.plain("Tap to see it", tools.text, tools.colours.text))
                let range = NSRange(location: 0, length: words.length)
                words.addAttribute(.chatHit, value: Carried(ChatHit.emote(emote)), range: range)
                out.append(words)
            }
        #endif
    }

    private func add(_ spot: ChatSpot, hit: ChatHit?) {
        var look: [NSAttributedString.Key: Any] = [.font: tools.text, .chatSpot: Carried(spot)]
        if let hit { look[.chatHit] = Carried(hit) }
        out.append(gap(spot.size, look))
    }

    // MARK: Room for pictures

    /// How far a picture stands above the line of the letters, so that its middle is that of the capitals.
    static func rise(_ height: CGFloat, _ font: UIFont) -> CGFloat { ((height + font.capHeight) / 2).rounded() }

    private struct Room {
        let up: CGFloat
        let down: CGFloat
        let width: CGFloat
    }

    private func gap(_ size: CGSize, _ look: [NSAttributedString.Key: Any]) -> NSAttributedString {
        let up = size.height > 0 ? Self.rise(size.height, tools.text) : 0
        let room = Carried(Room(up: up, down: size.height - up, width: size.width))
        var calls = CTRunDelegateCallbacks(
            version: kCTRunDelegateVersion1,
            dealloc: { Unmanaged<Carried<Room>>.fromOpaque($0).release() },
            getAscent: { Unmanaged<Carried<Room>>.fromOpaque($0).takeUnretainedValue().value.up },
            getDescent: { Unmanaged<Carried<Room>>.fromOpaque($0).takeUnretainedValue().value.down },
            getWidth: { Unmanaged<Carried<Room>>.fromOpaque($0).takeUnretainedValue().value.width }
        )
        var look = look
        look[.room] = CTRunDelegateCreate(&calls, Unmanaged.passRetained(room).toOpaque())
        return NSAttributedString(string: "\u{FFFC}", attributes: look)
    }
}
