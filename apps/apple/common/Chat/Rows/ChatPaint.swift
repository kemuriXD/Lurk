import CoreText
import UIKit

/// Draws a name with its 7TV pattern.
extension ChatPaintModel {
    /// A picture is laid over the name later, when it is there. Until then it has its own colour.
    var isGradient: Bool { (kind == .linear || kind == .radial) && !stops.isEmpty }

    /// `place` is where the name stands in `context`, which counts from the bottom left.
    func draw(_ run: CTRun, in place: CGRect, _ context: CGContext, scale: CGFloat) {
        for shadow in shadows.prefix(3) {
            context.saveGState()
            context.setShadow(
                offset: CGSize(width: shadow.right * scale, height: -shadow.down * scale),
                blur: shadow.radius * scale, color: ChatColours.colour(shadow.argb))
            CTRunDraw(run, context, CFRange())
            context.restoreGState()
        }
        guard isGradient, let gradient else {
            if shadows.isEmpty { CTRunDraw(run, context, CFRange()) }
            return
        }
        context.saveGState()
        context.setTextDrawingMode(.clip)
        CTRunDraw(run, context, CFRange())
        let options: CGGradientDrawingOptions = [.drawsBeforeStartLocation, .drawsAfterEndLocation]
        if kind == .radial {
            let middle = CGPoint(x: place.midX, y: place.midY)
            context.drawRadialGradient(
                gradient, startCenter: middle, startRadius: 0, endCenter: middle,
                endRadius: hypot(place.width, place.height) / 2, options: options)
        } else {
            let (start, end) = line(in: place)
            context.drawLinearGradient(gradient, start: start, end: end, options: options)
        }
        context.restoreGState()
    }

    /// As in CSS: 0 points up, 90 to the right, and the ends are as far out as the corners.
    private func line(in place: CGRect) -> (CGPoint, CGPoint) {
        let angle = Double(angle) * .pi / 180
        let way = CGPoint(x: sin(angle), y: cos(angle))
        let half = (abs(way.x) * place.width + abs(way.y) * place.height) / 2
        return (
            CGPoint(x: place.midX - way.x * half, y: place.midY - way.y * half),
            CGPoint(x: place.midX + way.x * half, y: place.midY + way.y * half)
        )
    }

    private var gradient: CGGradient? {
        let sorted = stops.sorted { $0.at < $1.at }
        var all = sorted
        if repeats, let first = sorted.first, let last = sorted.last, last.at - first.at > 0.02, last.at < 1 {
            let step = last.at - first.at
            var round = 1.0
            while first.at + round * step < 1 {
                all += sorted.map { Stop(at: $0.at + round * step, argb: $0.argb) }
                round += 1
            }
            all = all.filter { $0.at <= 1 }
        }
        let colours = all.map { ChatColours.colour($0.argb) } as CFArray
        let places = all.map { CGFloat(min(1, max(0, $0.at))) }
        return CGGradient(colorsSpace: CGColorSpace(name: CGColorSpace.sRGB), colors: colours, locations: places)
    }
}
