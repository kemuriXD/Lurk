import Foundation

extension ChatRowModel {
    /// What VoiceOver says for the row, in one go.
    func spoken(_ look: ChatLook, time: String?) -> String {
        if isLine { return heading ?? "" }
        var words = heading.map { $0 + ". " } ?? ""
        let message = deleted ? "Message deleted" : pieces.map { $0.spoken(look) }.joined()
        if !message.trimmingCharacters(in: .whitespaces).isEmpty {
            if let name = author?.name {
                words += reply?.name.map { "\(name), answering \($0): " } ?? "\(name): "
            }
            words += message
        }
        if let time { words += ", \(time)" }
        return words.trimmingCharacters(in: .whitespaces)
    }
}

extension ChatPieceModel {
    fileprivate func spoken(_ look: ChatLook) -> String {
        switch self {
        case let .text(text), let .mention(text, _, _), let .link(text, _): text
        case let .emote(emote): emote.isBlurred(look) ? "hidden emote" : emote.name
        case let .cheer(_, bits, _, _): "\(bits) bits"
        }
    }
}
