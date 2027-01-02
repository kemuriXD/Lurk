import UIKit

/// A place in a row for a badge or for an emote with what lies on top of it.
struct ChatSpot {
    struct Picture {
        let key: EmoteKey
        let size: CGSize
        /// Those that turn or move it. The others are in its sheet already.
        let effects: EmoteEffects
    }

    let size: CGSize
    /// From the bottom up, each centred.
    let pictures: [Picture]
}

extension ChatPictureModel {
    /// What shows it at `size`.
    func spot(_ size: CGSize, _ tools: ChatTools, effects: EmoteEffects = []) -> ChatSpot.Picture? {
        let pixels = size.height * tools.look.scale
        guard let address = url(scale: Double(pixels) / Double(max(1, height))) else { return nil }
        let key = EmoteKey(
            address: address.absoluteString, pixels: Int(pixels.rounded(.up)), effects: effects.inSheet)
        let colours = EmoteEffects.inSheet.subtracting([.still, .blurred])
        return ChatSpot.Picture(key: key, size: size, effects: effects.subtracting(colours))
    }
}

extension ChatEmoteModel {
    /// Whether it waits for a tap. An unlisted emote is shown unless the viewer chose otherwise.
    func isBlurred(_ look: ChatLook) -> Bool {
        (flagged && look.blursSensitive || unlisted && look.blursUnlisted) && !look.revealed.contains(id)
    }

    func isStill(_ look: ChatLook) -> Bool { flashing && !look.revealed.contains(id) }

    /// nil when there is no address to show it from.
    func spot(_ tools: ChatTools, room: CGFloat) -> ChatSpot? {
        let all = [self] + overlays
        let pictures = all.compactMap { $0.picture(tools, room: room) }
        guard let first = pictures.first, picture.url(scale: 1) != nil else { return nil }
        var size = first.size
        if first.effects.contains(.growX) { size.width = min(room, size.width * 2) }
        return ChatSpot(size: size, pictures: pictures)
    }

    private func picture(_ tools: ChatTools, room: CGFloat) -> ChatSpot.Picture? {
        var size = CGSize(
            width: CGFloat(max(1, picture.width)) * tools.emote, height: CGFloat(max(1, picture.height)) * tools.emote)
        // One wider than the row, or as high as it likes, would push everything else away.
        let most = 2 * 28 * tools.emote
        let fit = min(1, room / size.width, most / size.height)
        size = CGSize(width: size.width * fit, height: size.height * fit)
        var effects = EmoteEffects(rawValue: self.effects).subtracting([.still, .blurred])
        if isStill(tools.look) { effects.insert(.still) }
        if isBlurred(tools.look) { effects.insert(.blurred) }
        return picture.spot(size, tools, effects: effects)
    }
}
