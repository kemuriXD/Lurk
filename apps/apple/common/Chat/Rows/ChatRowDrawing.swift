import CoreText
import UIKit

/// A row laid out once, away from the main thread. Its text and icons become one picture; badges and emotes are layers
/// over it, because they arrive later and move.
final class ChatRowDrawing: @unchecked Sendable {
    struct PlacedSpot {
        let spot: ChatSpot
        let frame: CGRect
    }

    struct PlacedHit {
        let hit: ChatHit
        let frame: CGRect
    }

    /// A pattern for the name that is a picture.
    struct PlacedPaint {
        let key: EmoteKey
        let frame: CGRect
    }

    let model: ChatRowModel
    let tools: ChatTools
    let height: CGFloat
    let card: CGRect?
    /// What the picture covers.
    let area: CGRect
    let spoken: String
    let spots: [PlacedSpot]
    let hits: [PlacedHit]
    let paint: PlacedPaint?
    private let lines: [ChatLines.Line]
    private let icons: [ChatLines.PlacedIcon]
    private let boxes: [CGRect]

    init(_ model: ChatRowModel, _ tools: ChatTools) {
        self.model = model
        self.tools = tools
        var page = ChatLines(tools, pad: model.style == nil ? 0 : tools.cardPad)
        page.lay(model)
        height = page.bottom.rounded(.up)
        card = model.style == nil ? nil : CGRect(x: 0, y: 0, width: tools.width, height: height)
        spots = page.spots
        hits = page.hits
        lines = page.lines
        icons = page.icons
        boxes = page.boxes
        // Most messages are short, so the picture is only as wide as the longest line. Shadows need a little more.
        let edge: CGFloat = 4
        let right = max(page.right, page.icons.map(\.frame.maxX).max() ?? 0, page.boxes.map(\.maxX).max() ?? 0)
        area = CGRect(
            x: -edge, y: -edge, width: min(tools.width, right.rounded(.up)) + 2 * edge, height: height + 2 * edge)
        let name = page.names.reduce(CGRect.null) { $0.union($1) }
        if let paint = model.author?.paint, paint.kind == .picture, let address = paint.pictureUrl, !name.isNull {
            let pixels = Int((name.height * tools.look.scale * 2).rounded(.up))
            self.paint = PlacedPaint(key: EmoteKey(address: address, pixels: pixels), frame: name)
        } else {
            paint = nil
        }
        let time = tools.look.showsTimes ? model.sentAt.map(tools.clock) : nil
        spoken = model.spoken(tools.look, time: time)
    }

    /// What was drawn. `name` is only the name, in places where its picture shows.
    final class Pictures: @unchecked Sendable {
        let text: CGImage
        let name: CGImage?

        init(text: CGImage, name: CGImage?) {
            self.text = text
            self.name = name
        }

        var bytes: Int { text.bytesPerRow * text.height + (name.map { $0.bytesPerRow * $0.height } ?? 0) }
    }

    /// From any thread. nil only without memory.
    func draw() -> Pictures? {
        guard let text = canvas() else { return nil }
        for box in boxes {
            let corner = tools.boxCorner
            text.addPath(CGPath(roundedRect: turned(box), cornerWidth: corner, cornerHeight: corner, transform: nil))
            text.setFillColor(tools.colours.myBox)
            text.fillPath()
        }
        for icon in icons {
            let scale = tools.look.scale
            if let image = ChatIcons.icon(icon.name, side: icon.frame.width, colour: icon.colour, scale: scale) {
                text.draw(image, in: turned(icon.frame))
            }
        }
        for line in lines { draw(line, text) }
        var name: CGContext?
        if paint != nil {
            name = canvas()
            for line in lines { name.map { drawName(line, $0) } }
        }
        return text.makeImage().map { Pictures(text: $0, name: name?.makeImage()) }
    }

    private func canvas() -> CGContext? {
        let scale = tools.look.scale
        let context = CGContext.clear(
            width: max(1, Int((area.width * scale).rounded())), height: max(1, Int((area.height * scale).rounded())))
        context?.scaleBy(x: scale, y: scale)
        context?.translateBy(x: -area.minX, y: 0)
        return context
    }

    /// The same place counted from the bottom.
    private func turned(_ rect: CGRect) -> CGRect {
        CGRect(x: rect.minX, y: area.maxY - rect.maxY, width: rect.width, height: rect.height)
    }

    private func draw(_ line: ChatLines.Line, _ context: CGContext) {
        context.textPosition = CGPoint(x: line.start.x, y: area.maxY - line.start.y)
        guard let paint = model.author?.paint, line.hasName, paint.kind != nil else {
            return CTLineDraw(line.line, context)
        }
        for run in line.line.runs {
            if run.looks[.chatPaint] != nil {
                let place = turned(line.frame(of: run, tools.name))
                paint.draw(run, in: place, context, scale: tools.look.scale)
            } else {
                CTRunDraw(run, context, CFRange())
            }
        }
    }

    private func drawName(_ line: ChatLines.Line, _ context: CGContext) {
        context.textPosition = CGPoint(x: line.start.x, y: area.maxY - line.start.y)
        for run in line.line.runs where run.looks[.chatPaint] != nil { CTRunDraw(run, context, CFRange()) }
    }
}

extension CTLine {
    var runs: [CTRun] { CTLineGetGlyphRuns(self) as? [CTRun] ?? [] }
}

extension CTRun {
    var looks: [NSAttributedString.Key: Any] {
        CTRunGetAttributes(self) as? [NSAttributedString.Key: Any] ?? [:]
    }

    /// Where it begins in its line, from the left, whichever way it is written.
    var start: CGFloat {
        var first = CGPoint.zero
        if CTRunGetGlyphCount(self) > 0 { CTRunGetPositions(self, CFRange(location: 0, length: 1), &first) }
        return first.x
    }

    var width: CGFloat { CTRunGetTypographicBounds(self, CFRange(), nil, nil, nil) }
}
