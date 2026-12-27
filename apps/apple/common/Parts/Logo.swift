import SwiftUI

/// Lurk's face peeking round the corner: the wall is an L, and the face comes out from behind it.
struct Logo: View {
    static let side: CGFloat = 120

    /// 0 is behind the wall, 1 is all the way out.
    var out: CGFloat = 1
    /// How open the eye is.
    var eyelid: CGFloat = 1
    @Environment(\.colors) private var colors

    var body: some View {
        ZStack {
            Face().fill(colors.accent)
            EyeWhite().fill(.white)
                .scaleEffect(y: eyelid, anchor: LogoSpace.unit(x: 180.8, y: 434))
            Pupil().fill(colors.background)
                .offset(x: LogoSpace.length(2.4) * out, y: LogoSpace.length(1.8) * out)
                .opacity(eyelid < 0.5 ? 0 : 1)
        }
        .offset(x: LogoSpace.length(36) * out)
        .overlay { Wall().fill(colors.text) }
        .frame(width: Self.side, height: Self.side)
        .accessibilityHidden(true)
    }
}

/// The logo is drawn in the numbers of its first drawing, 240 wide with its middle at (206, 458).
private enum LogoSpace {
    private static let scale: CGFloat = 75 / 64

    static func length(_ value: CGFloat) -> CGFloat { value * scale }

    static func point(_ across: CGFloat, _ down: CGFloat) -> CGPoint {
        CGPoint(x: Logo.side / 2 + (across - 206) * scale, y: Logo.side / 2 + (down - 458) * scale)
    }

    static func unit(x across: CGFloat, y down: CGFloat) -> UnitPoint {
        let place = point(across, down)
        return UnitPoint(x: place.x / Logo.side, y: place.y / Logo.side)
    }

    static func circle(_ across: CGFloat, _ down: CGFloat, radius: CGFloat) -> Path {
        let middle = point(across, down)
        let half = length(radius)
        return Path(ellipseIn: CGRect(x: middle.x - half, y: middle.y - half, width: half * 2, height: half * 2))
    }
}

private struct Wall: Shape {
    func path(in _: CGRect) -> Path {
        let at = LogoSpace.point
        var path = Path()
        path.move(to: at(162.8, 422))
        path.addCurve(to: at(177.2, 407.6), control1: at(162.8, 414.047), control2: at(169.247, 407.6))
        path.addLine(to: at(182, 407.6))
        path.addCurve(to: at(196.4, 422), control1: at(189.953, 407.6), control2: at(196.4, 414.047))
        path.addLine(to: at(196.4, 467.6))
        path.addCurve(to: at(203.6, 474.8), control1: at(196.4, 471.577), control2: at(199.623, 474.8))
        path.addLine(to: at(234.8, 474.8))
        path.addCurve(to: at(249.2, 489.2), control1: at(242.753, 474.8), control2: at(249.2, 481.247))
        path.addLine(to: at(249.2, 494))
        path.addCurve(to: at(234.8, 508.4), control1: at(249.2, 501.953), control2: at(242.753, 508.4))
        path.addLine(to: at(177.2, 508.4))
        path.addCurve(to: at(162.8, 494), control1: at(169.247, 508.4), control2: at(162.8, 501.953))
        path.closeSubpath()
        return path
    }
}

private struct Face: Shape {
    func path(in _: CGRect) -> Path {
        var path = Path()
        path.addArc(
            center: LogoSpace.point(167.6, 438.8), radius: LogoSpace.length(26.4),
            startAngle: .degrees(-90), endAngle: .degrees(90), clockwise: false
        )
        path.closeSubpath()
        return path
    }
}

private struct EyeWhite: Shape {
    func path(in _: CGRect) -> Path { LogoSpace.circle(180.8, 434, radius: 7.8) }
}

private struct Pupil: Shape {
    func path(in _: CGRect) -> Path { LogoSpace.circle(180.8, 434, radius: 3.9) }
}
