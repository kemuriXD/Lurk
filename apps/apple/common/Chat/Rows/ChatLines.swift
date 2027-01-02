import CoreText
import UIKit

/// Lays the lines of a row under each other. Everything is measured from the row's top left.
struct ChatLines {
    struct Line {
        let line: CTLine
        /// Where its letters stand.
        let start: CGPoint
        /// The name of the one who wrote it is in it, and has a pattern.
        let hasName: Bool

        func frame(of run: CTRun, _ font: UIFont) -> CGRect {
            CGRect(
                x: start.x + run.start, y: start.y - font.ascender, width: run.width,
                height: font.ascender - font.descender)
        }
    }

    struct PlacedIcon {
        let name: IconName
        let frame: CGRect
        let colour: CGColor
    }

    private let tools: ChatTools
    private let pad: CGFloat
    /// Where the next thing goes.
    private var top: CGFloat
    private(set) var right: CGFloat = 0
    private(set) var lines: [Line] = []
    private(set) var icons: [PlacedIcon] = []
    private(set) var boxes: [CGRect] = []
    private(set) var names: [CGRect] = []
    private(set) var spots: [ChatRowDrawing.PlacedSpot] = []
    private(set) var hits: [ChatRowDrawing.PlacedHit] = []

    init(_ tools: ChatTools, pad: CGFloat) {
        self.tools = tools
        self.pad = pad
        top = pad
    }

    var bottom: CGFloat { top + pad }
    private var width: CGFloat { tools.width - 2 * pad }

    mutating func lay(_ row: ChatRowModel) {
        if row.isLine {
            lay(
                row.heading ?? "", tools.line, tools.colours.quiet, icon: .eyeOff, side: tools.lineIcon)
            return
        }
        let hasMessage = row.deleted || !row.pieces.isEmpty
        if let heading = row.heading {
            if let style = row.style {
                lay(heading, tools.head, tools.colours.head(style), icon: style.icon(heading), side: tools.headIcon)
            } else {
                lay(heading, tools.line, tools.colours.quiet, icon: nil, side: 0)
            }
            if hasMessage { top += row.style == nil ? tools.underQuote : tools.cardGap }
        }
        guard hasMessage else { return }
        if let reply = row.reply { lay(reply) }
        let text = ChatRowText(tools, room: width).message(row)
        lay(text, tools.text, left: pad, width: width)
    }

    /// Words with an icon before them.
    private mutating func lay(_ text: String, _ font: UIFont, _ colour: CGColor, icon: IconName?, side: CGFloat) {
        var start = pad
        if let icon {
            let line = font.ascender - font.descender
            icons.append(
                PlacedIcon(
                    name: icon, frame: CGRect(x: pad, y: top + (line - side) / 2, width: side, height: side),
                    colour: colour))
            start += side + tools.iconGap
        }
        lay(ChatRowText.plain(text, font, colour), font, left: start, width: pad + width - start)
    }

    /// One line, however long the message was.
    private mutating func lay(_ reply: ChatReplyModel) {
        let words = [reply.name, reply.text].compactMap { $0 }.joined(separator: ": ")
        guard !words.isEmpty else { return }
        let font = tools.quote
        let high = font.ascender - font.descender
        let side = tools.quoteIcon
        let colour = tools.colours.quiet
        icons.append(
            PlacedIcon(
                name: .reply, frame: CGRect(x: pad, y: top + (high - side) / 2, width: side, height: side),
                colour: colour))
        let start = pad + side + tools.quoteIconGap
        let whole = CTLineCreateWithAttributedString(ChatRowText.plain(words, font, colour))
        let dots = CTLineCreateWithAttributedString(ChatRowText.plain("…", font, colour))
        let line = CTLineCreateTruncatedLine(whole, pad + width - start, .end, dots) ?? whole
        lines.append(Line(line: line, start: CGPoint(x: start, y: top + font.ascender), hasName: false))
        right = max(right, start + CTLineGetTypographicBounds(line, nil, nil, nil))
        top += high + tools.underQuote
    }

    private mutating func lay(_ text: NSAttributedString, _ font: UIFont, left: CGFloat, width: CGFloat) {
        guard text.length > 0 else { return }
        let setter = CTTypesetterCreateWithAttributedString(text)
        var at = 0
        while at < text.length {
            if at > 0 { top += tools.betweenLines }
            let count = max(1, CTTypesetterSuggestLineBreak(setter, at, Double(width)))
            let line = CTTypesetterCreateLine(setter, CFRange(location: at, length: count))
            add(line, font, left: left)
            at += count
        }
    }

    private mutating func add(_ line: CTLine, _ font: UIFont, left: CGFloat) {
        var up: CGFloat = 0
        var down: CGFloat = 0
        let wide = CTLineGetTypographicBounds(line, &up, &down, nil)
        up = max(up, font.ascender)
        down = max(down, -font.descender)
        let start = CGPoint(x: left, y: top + up)
        var hasName = false
        for run in line.runs {
            let looks = run.looks
            let frame = CGRect(x: left + run.start, y: top, width: run.width, height: up + down)
            if looks[.chatPaint] != nil {
                hasName = true
                names.append(Line(line: line, start: start, hasName: true).frame(of: run, tools.name))
            }
            if looks[.chatBox] != nil { addBox(run, start) }
            if let spot = looks[.chatSpot] as? Carried<ChatSpot> {
                let size = spot.value.size
                let rise = ChatRowText.rise(size.height, tools.text)
                let place = CGRect(x: frame.minX, y: start.y - rise, width: size.width, height: size.height)
                spots.append(ChatRowDrawing.PlacedSpot(spot: spot.value, frame: place))
            }
            if let hit = looks[.chatHit] as? Carried<ChatHit> {
                hits.append(ChatRowDrawing.PlacedHit(hit: hit.value, frame: frame))
            }
        }
        lines.append(Line(line: line, start: start, hasName: hasName))
        right = max(right, left + wide)
        top += up + down
    }

    /// The name and the room at each side are runs of their own, and one box.
    private mutating func addBox(_ run: CTRun, _ start: CGPoint) {
        let font = tools.text
        let box = CGRect(
            x: start.x + run.start, y: start.y - font.ascender, width: run.width,
            height: font.ascender - font.descender)
        if let last = boxes.last, last.minY == box.minY, abs(last.maxX - box.minX) < 1 {
            boxes[boxes.count - 1] = last.union(box)
        } else {
            boxes.append(box)
        }
    }
}
