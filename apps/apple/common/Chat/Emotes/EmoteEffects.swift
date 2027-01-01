import Foundation
import QuartzCore

/// What is done to an emote. The first ones are FrankerFaceZ's, bit for bit as the core hands them over.
struct EmoteEffects: OptionSet, Hashable, Sendable {
    let rawValue: Int

    static let flipX = EmoteEffects(rawValue: 1 << 1)
    static let flipY = EmoteEffects(rawValue: 1 << 2)
    static let growX = EmoteEffects(rawValue: 1 << 3)
    static let slide = EmoteEffects(rawValue: 1 << 4)
    static let appear = EmoteEffects(rawValue: 1 << 5)
    static let leave = EmoteEffects(rawValue: 1 << 6)
    static let rotate = EmoteEffects(rawValue: 1 << 7)
    static let rotate90 = EmoteEffects(rawValue: 1 << 8)
    static let greyscale = EmoteEffects(rawValue: 1 << 9)
    static let sepia = EmoteEffects(rawValue: 1 << 10)
    static let rainbow = EmoteEffects(rawValue: 1 << 11)
    static let hyperRed = EmoteEffects(rawValue: 1 << 12)
    static let shake = EmoteEffects(rawValue: 1 << 13)
    static let cursed = EmoteEffects(rawValue: 1 << 14)
    static let jam = EmoteEffects(rawValue: 1 << 15)
    static let bounce = EmoteEffects(rawValue: 1 << 16)
    static let noSpace = EmoteEffects(rawValue: 1 << 17)

    /// Lurk's own: an emote that may flash stands still, and one not for every eye is blurred, until it is tapped.
    static let still = EmoteEffects(rawValue: 1 << 29)
    static let blurred = EmoteEffects(rawValue: 1 << 30)

    /// These change the pixels, so they are made together with the sheet.
    static let inSheet: EmoteEffects = [.greyscale, .sepia, .rainbow, .hyperRed, .cursed, .still, .blurred]
    /// These move the whole emote.
    static let moving: EmoteEffects = [.slide, .appear, .leave, .rotate, .shake, .jam, .bounce]

    var inSheet: EmoteEffects { intersection(.inSheet) }
    var moves: Bool { !isDisjoint(with: .moving) && isDisjoint(with: [.still, .blurred]) }
}

/// How an emote stands at a moment.
struct EmotePose {
    var transform = CATransform3DIdentity
    var opacity: Float = 1

    /// How it stands while nothing moves.
    init(_ effects: EmoteEffects) {
        if effects.contains(.rotate90) { transform = CATransform3DMakeRotation(.pi / 2, 0, 0, 1) }
        let wide: CGFloat = effects.contains(.growX) ? 2 : 1
        let across = effects.contains(.flipX) ? -wide : wide
        let down: CGFloat = effects.contains(.flipY) ? -1 : 1
        transform = CATransform3DScale(transform, across, down, 1)
    }

    /// The same at `time`, in seconds on any clock. Emotes with the same effect move together.
    init(_ effects: EmoteEffects, size: CGSize, at time: Double) {
        self.init(effects)
        func turn(_ seconds: Double) -> Double { time.truncatingRemainder(dividingBy: seconds) / seconds }
        var shift = CGPoint.zero
        if effects.contains(.shake) { shift.x += sin(turn(0.15) * 2 * .pi) * size.height * 0.07 }
        if effects.contains(.bounce) { shift.y -= abs(sin(turn(1) * .pi)) * size.height * 0.2 }
        if effects.contains(.slide) { shift.x += sin(turn(2) * 2 * .pi) * size.width * 0.25 }
        if effects.contains(.jam) {
            shift.x += sin(turn(0.6) * 2 * .pi) * size.width * 0.08
            shift.y += cos(turn(0.6) * 2 * .pi) * size.height * 0.06
        }
        if effects.contains(.rotate) {
            transform = CATransform3DConcat(transform, CATransform3DMakeRotation(turn(1.5) * 2 * .pi, 0, 0, 1))
        }
        transform = CATransform3DConcat(transform, CATransform3DMakeTranslation(shift.x, shift.y, 0))
        if effects.contains(.appear) { opacity *= Float(min(1, turn(3) * 2)) }
        if effects.contains(.leave) { opacity *= Float(min(1, 2 - turn(3) * 2)) }
    }
}
