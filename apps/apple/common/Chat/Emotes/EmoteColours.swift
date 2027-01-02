import Accelerate
import CoreGraphics

extension EmoteSheet {
    /// Once round all colours.
    private static let rainbow = 2.0
    private static let rainbowStep = 0.05

    /// The same sheet with other colours, or blurred. nil only if there is no memory for it.
    func recoloured(_ effects: EmoteEffects, plan: SheetPlan) -> EmoteSheet? {
        var fixed: [ColourMatrix] = []
        if effects.contains(.greyscale) { fixed.append(.saturation(0)) }
        if effects.contains(.sepia) { fixed.append(.sepia) }
        if effects.contains(.hyperRed) { fixed.append(.hyperRed) }
        if effects.contains(.cursed) { fixed.append(.cursed) }
        let turns = effects.contains(.rainbow) && effects.isDisjoint(with: [.still, .blurred])
        guard turns || !fixed.isEmpty || effects.contains(.blurred) else { return self }

        // The rainbow goes round while the emote plays, and both have to end together.
        let whole = turns ? seconds * max(1, (Self.rainbow / seconds).rounded(.up)) : seconds
        let count = turns ? max(2, min(plan.most, Int(whole / Self.rainbowStep))) : windows.count
        let times = turns ? (0..<count).map { whole * Double($0) / Double(count) } : [0] + ends.dropLast()
        let rounds = max(1, (whole / Self.rainbow).rounded())
        guard let canvas = plan.canvas(for: count) else { return nil }
        for (index, time) in times.enumerated() {
            guard let picture = still(turns ? self.picture(at: time + 0.0001) : index) else { continue }
            let place = plan.place(index, in: canvas)
            canvas.draw(picture, in: place)
            let hue = turns ? [ColourMatrix.hue(time / whole * rounds * 2 * .pi)] : []
            canvas.recolour(place, fixed + hue)
            if effects.contains(.blurred) { canvas.blur(place) }
        }
        return plan.sheet(canvas, ends: turns ? times.dropFirst() + [whole] : ends)
    }
}

/// What a pixel's red, green and blue become, each as a sum of the three and of a fixed part.
struct ColourMatrix {
    /// Three rows: red, green and blue after. Four columns: red, green and blue before, and the fixed part.
    let rows: [[Double]]

    static func saturation(_ amount: Double) -> ColourMatrix {
        let grey = [0.213, 0.715, 0.072]
        return ColourMatrix(
            rows: (0..<3).map { row in
                (0..<3).map { grey[$0] * (1 - amount) + ($0 == row ? amount : 0) } + [0]
            })
    }

    static let sepia = ColourMatrix(rows: [
        [0.393, 0.769, 0.189, 0], [0.349, 0.686, 0.168, 0], [0.272, 0.534, 0.131, 0],
    ])

    /// Nothing but dark and glowing red.
    static let hyperRed = ColourMatrix(rows: [
        [0.6, 1.8, 0.4, -0.6], [0.1, 0.3, 0.1, -0.25], [0.1, 0.3, 0.1, -0.25],
    ])

    /// Dark and hard black and white.
    static let cursed = ColourMatrix(rows: Array(repeating: [0.373, 1.251, 0.126, -0.75], count: 3))

    /// Every colour moved on round the circle by `angle`.
    static func hue(_ angle: Double) -> ColourMatrix {
        let cosine = cos(angle)
        let sine = sin(angle)
        return ColourMatrix(rows: [
            [
                0.213 + cosine * 0.787 - sine * 0.213, 0.715 - cosine * 0.715 - sine * 0.715,
                0.072 - cosine * 0.072 + sine * 0.928, 0,
            ],
            [
                0.213 - cosine * 0.213 + sine * 0.143, 0.715 + cosine * 0.285 + sine * 0.140,
                0.072 - cosine * 0.072 - sine * 0.283, 0,
            ],
            [
                0.213 - cosine * 0.213 - sine * 0.787, 0.715 - cosine * 0.715 + sine * 0.715,
                0.072 + cosine * 0.928 + sine * 0.072, 0,
            ],
        ])
    }

    private static let divisor: Int32 = 1024

    /// For pixels with blue first and the share of see-through last, which the colours are already multiplied by. The
    /// fixed part goes by that share too.
    fileprivate var forPixels: [Int16] {
        func part(_ row: Int, _ column: Int) -> Int16 { Int16((rows[row][column] * Double(Self.divisor)).rounded()) }
        return [
            part(2, 2), part(1, 2), part(0, 2), 0,
            part(2, 1), part(1, 1), part(0, 1), 0,
            part(2, 0), part(1, 0), part(0, 0), 0,
            part(2, 3), part(1, 3), part(0, 3), Int16(Self.divisor),
        ]
    }

    fileprivate func apply(to pixels: inout vImage_Buffer) {
        vImageMatrixMultiply_ARGB8888(&pixels, &pixels, forPixels, Self.divisor, nil, nil, vImage_Flags(kvImageNoFlags))
        // No colour may be stronger than its share, or it would glow.
        vImageClipToAlpha_RGBA8888(&pixels, &pixels, vImage_Flags(kvImageNoFlags))
    }
}

extension CGContext {
    /// The pixels of a part of it. `place` counts from the bottom left and memory from the top.
    private func pixels(_ place: CGRect) -> vImage_Buffer? {
        guard let data else { return nil }
        let start = (height - Int(place.maxY)) * bytesPerRow + Int(place.minX) * 4
        return vImage_Buffer(
            data: data + start, height: vImagePixelCount(place.height), width: vImagePixelCount(place.width),
            rowBytes: bytesPerRow
        )
    }

    fileprivate func recolour(_ place: CGRect, _ matrices: [ColourMatrix]) {
        guard var pixels = pixels(place) else { return }
        for matrix in matrices { matrix.apply(to: &pixels) }
    }

    /// Until nothing of it can be made out.
    fileprivate func blur(_ place: CGRect) {
        guard var pixels = pixels(place) else { return }
        let size = UInt32(place.height / 3) | 1
        var copy = vImage_Buffer()
        guard vImageBuffer_Init(&copy, pixels.height, pixels.width, 32, vImage_Flags(kvImageNoFlags)) == kvImageNoError
        else { return }
        defer { free(copy.data) }
        for _ in 0..<2 {
            let edge = vImage_Flags(kvImageEdgeExtend)
            vImageBoxConvolve_ARGB8888(&pixels, &copy, nil, 0, 0, size, size, nil, edge)
            vImageBoxConvolve_ARGB8888(&copy, &pixels, nil, 0, 0, size, size, nil, edge)
        }
    }
}
