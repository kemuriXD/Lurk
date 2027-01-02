import SwiftUI
import UIKit

/// Keeps the rows of a page laid out while they come and go on screen.
@MainActor
final class ChatRowShelf {
    private var tools: ChatTools?
    private var made: [ObjectIdentifier: ChatRowDrawing] = [:]

    func drawing(_ row: ChatRowModel, _ look: ChatLook, width: CGFloat) -> ChatRowDrawing {
        var tools = tools
        if tools?.look != look || tools?.width != width {
            tools = ChatTools(look, width: width)
            self.tools = tools
            made = [:]
        }
        let key = ObjectIdentifier(row.row)
        if let drawing = made[key] { return drawing }
        let drawing = ChatRowDrawing(row, tools ?? ChatTools(look, width: width))
        made[key] = drawing
        return drawing
    }
}

/// One line of chat by itself, as it is in the list.
struct ChatRowView: UIViewRepresentable {
    let row: ChatRowModel
    let look: ChatLook
    let shelf: ChatRowShelf
    let clock: EmoteClock
    let choose: (ChatHit) -> Void

    func makeUIView(context _: Context) -> Line { Line() }

    func updateUIView(_ line: Line, context _: Context) {
        line.choose = choose
        line.clock = clock
        line.drawing = { [row, look, shelf] in shelf.drawing(row, look, width: $0) }
        line.setNeedsLayout()
    }

    func sizeThatFits(_ size: ProposedViewSize, uiView _: Line, context _: Context) -> CGSize? {
        let width = size.width ?? 0
        guard width > 0, width < .infinity else { return nil }
        return CGSize(width: width, height: shelf.drawing(row, look, width: width).height)
    }

    static func dismantleUIView(_ line: Line, coordinator _: ()) { line.cell.clear() }

    final class Line: UIView {
        let cell = ChatCell()
        var choose: (ChatHit) -> Void = { _ in }
        var clock: EmoteClock?
        var drawing: (CGFloat) -> ChatRowDrawing? = { _ in nil }

        init() {
            super.init(frame: .zero)
            addSubview(cell)
            addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(tapped)))
            cell.onChoose = { [weak self] in self?.choose($0) }
        }

        @available(*, unavailable) required init?(coder _: NSCoder) { nil }

        override func layoutSubviews() {
            super.layoutSubviews()
            cell.frame = bounds
            guard bounds.width > 0, let clock, let row = drawing(bounds.width), cell.row !== row else { return }
            cell.show(row, row.draw(), margin: 0, clock: clock)
        }

        @objc private func tapped(_ tap: UITapGestureRecognizer) {
            if let hit = cell.row?.hit(at: tap.location(in: self)) { choose(hit) }
        }
    }
}

/// An emote by itself, as large as there is room for.
struct LargeEmote: UIViewRepresentable {
    let emote: ChatEmoteModel
    let look: ChatLook
    let clock: EmoteClock

    private static let room = CGSize(width: 240, height: 96)

    func makeUIView(context _: Context) -> Stack { Stack() }

    func updateUIView(_ stack: Stack, context _: Context) {
        stack.show(spot?.pictures ?? [], clock)
    }

    func sizeThatFits(_: ProposedViewSize, uiView _: Stack, context _: Context) -> CGSize? { spot?.size ?? .zero }

    static func dismantleUIView(_ stack: Stack, coordinator _: ()) { stack.clear() }

    /// It was asked for, so nothing of it is hidden.
    private var spot: ChatSpot? {
        var look = look
        look.emotes = .normal
        look.system = 1
        let high = CGFloat(max(1, emote.picture.height))
        let wide = CGFloat(max(1, emote.picture.width))
        look.zoom = min(Self.room.height / high, Self.room.width / wide)
        look.revealed.formUnion(([emote] + emote.overlays).map(\.id))
        return emote.spot(ChatTools(look, width: Self.room.width), room: Self.room.width)
    }

    final class Stack: UIView {
        private var layers: [EmoteLayer] = []

        func show(_ pictures: [ChatSpot.Picture], _ clock: EmoteClock) {
            while layers.count < pictures.count {
                layers.append(EmoteLayer())
                layer.addSublayer(layers[layers.count - 1])
            }
            for (layer, picture) in zip(layers, pictures) {
                let size = picture.size
                layer.show(
                    picture.key, picture.effects,
                    at: CGRect(
                        x: bounds.midX - size.width / 2, y: bounds.midY - size.height / 2, width: size.width,
                        height: size.height), clock: clock)
            }
        }

        override func layoutSubviews() {
            super.layoutSubviews()
            for layer in layers { layer.position = CGPoint(x: bounds.midX, y: bounds.midY) }
        }

        func clear() { layers.forEach { $0.clear() } }
    }
}
