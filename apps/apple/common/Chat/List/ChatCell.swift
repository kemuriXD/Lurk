import UIKit

/// A layer that changes at once. Else a row used again would show its old text for a quarter of a second.
private final class PlainLayer: CALayer {
    override func action(forKey _: String) -> (any CAAction)? { nil }
}

/// One row on screen. It only places what was made before: a card, a picture of the text, and the emotes over it.
final class ChatCell: UICollectionViewCell {
    static let name = "row"

    private let card = PlainLayer()
    private let text = PlainLayer()
    private var emotes: [EmoteLayer] = []
    /// A name whose pattern is a picture, and the shape of its letters.
    private var paint: EmoteLayer?
    private var letters: PlainLayer?
    private(set) var row: ChatRowDrawing?
    /// Told when VoiceOver comes to this row.
    var onRead: (ChatCell) -> Void = { _ in }
    /// Told what VoiceOver is asked to do with this row.
    var onChoose: (ChatHit) -> Void = { _ in }

    override init(frame: CGRect) {
        super.init(frame: frame)
        isAccessibilityElement = true
        accessibilityTraits = .staticText
        contentView.layer.addSublayer(card)
        contentView.layer.addSublayer(text)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) { nil }

    func show(_ row: ChatRowDrawing, _ pictures: ChatRowDrawing.Pictures?, margin: CGFloat, clock: EmoteClock) {
        self.row = row
        accessibilityLabel = row.spoken
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        card.isHidden = row.card == nil
        if let style = row.model.style, let frame = row.card {
            card.backgroundColor = row.tools.colours.card(style, isOverVideo: row.tools.look.isOverVideo)
            card.cornerRadius = 12 * ChatLook.unit
            card.cornerCurve = .continuous
            card.frame = frame.offsetBy(dx: margin, dy: 0)
        }
        text.contentsScale = row.tools.look.scale
        text.frame = row.area.offsetBy(dx: margin, dy: 0)
        text.contents = pictures?.text
        place(row.spots, margin, clock)
        place(row.paint, pictures, row, margin, clock)
        CATransaction.commit()
    }

    func clear() {
        row = nil
        text.contents = nil
        for emote in emotes { emote.clear() }
        paint?.clear()
    }

    private func place(_ spots: [ChatRowDrawing.PlacedSpot], _ margin: CGFloat, _ clock: EmoteClock) {
        var used = 0
        for placed in spots {
            for picture in placed.spot.pictures {
                if used == emotes.count {
                    emotes.append(EmoteLayer())
                    contentView.layer.addSublayer(emotes[used])
                }
                let frame = CGRect(
                    x: margin + placed.frame.midX - picture.size.width / 2,
                    y: placed.frame.midY - picture.size.height / 2, width: picture.size.width,
                    height: picture.size.height)
                emotes[used].show(picture.key, picture.effects, at: frame, clock: clock)
                emotes[used].isHidden = false
                used += 1
            }
        }
        for emote in emotes[used...] {
            emote.clear()
            emote.isHidden = true
        }
    }

    private func place(
        _ placed: ChatRowDrawing.PlacedPaint?, _ pictures: ChatRowDrawing.Pictures?, _ row: ChatRowDrawing,
        _ margin: CGFloat, _ clock: EmoteClock
    ) {
        guard let placed, let name = pictures?.name else {
            paint?.clear()
            paint?.isHidden = true
            return
        }
        let layer = paint ?? EmoteLayer()
        let mask = letters ?? PlainLayer()
        if paint == nil {
            layer.mask = mask
            contentView.layer.addSublayer(layer)
            paint = layer
            letters = mask
        }
        layer.show(placed.key, [], at: placed.frame.offsetBy(dx: margin, dy: 0), clock: clock)
        layer.contentsGravity = .resizeAspectFill
        layer.isHidden = false
        mask.contents = name
        mask.contentsScale = row.tools.look.scale
        mask.frame = row.area.offsetBy(dx: -placed.frame.minX, dy: -placed.frame.minY)
    }

    // MARK: VoiceOver

    override func accessibilityElementDidBecomeFocused() { onRead(self) }

    /// A link can't be tapped with VoiceOver, as the row is read in one go. So each is something to do with the row.
    override var accessibilityCustomActions: [UIAccessibilityCustomAction]? {
        get {
            guard let row else { return nil }
            var seen: Set<String> = []
            return row.hits.compactMap { placed -> UIAccessibilityCustomAction? in
                guard let words = placed.hit.action(row.tools.look), seen.insert(words).inserted else { return nil }
                return UIAccessibilityCustomAction(name: words) { [weak self] _ in
                    self?.onChoose(placed.hit)
                    return true
                }
            }
        }
        set { super.accessibilityCustomActions = newValue }
    }
}

extension ChatHit {
    fileprivate func action(_ look: ChatLook) -> String? {
        switch self {
        case let .link(url): "Open \(url.host() ?? "link")"
        case let .emote(emote):
            emote.isBlurred(look) || emote.isStill(look) ? "Show hidden emote" : "About the emote \(emote.name)"
        case let .person(author): "About \(author.name)"
        case .mention: nil
        }
    }
}
