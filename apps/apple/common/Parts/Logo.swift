import SwiftUI

/// The logo in its box of 120, with the numbers of its drawing.
private enum Mark {
    static let middle = 60.0
    static let left = 9.287
    static let top = 0.835
    static let right = 110.713
    static let bottom = 119.165
    static let thick = 27.5
    static let corner = 0.4286 * thick

    /// The wall's right edge and the foot's top edge, with the gap that is left between them and the face.
    static let wall = left + thick
    static let floor = bottom - thick
    static let gap = 8.45

    static let faceLeft = wall + gap
    static let faceTop = 6.47
    static let faceRadius = (floor - 11.27 - faceTop) / 2
    static let faceMiddle = faceTop + faceRadius
    /// From where the face starts, to be hidden by the wall.
    static let faceWay = faceRadius + gap + 1

    // The eye was drawn for a face with a radius of 30.99 and grows with it.
    static let eyeScale = faceRadius / 30.99
    static let eyeX = 15.6 * eyeScale
    static let eyeY = -3.63 * eyeScale
    static let eyeRadius = 9.39 * eyeScale
    static let pupilRadius = 4.565 * eyeScale
    static let pupilWay = 4.82 * eyeScale
}

/// Draws one moment of the opening. The colours are the logo's own, whatever the app is set to.
struct OpeningDrawing {
    let pose: OpeningPose
    /// How far the logo stands above the middle of the screen, in points.
    let raise: CGFloat
    /// Points to one unit of the drawing.
    var scale: CGFloat = Geist.pointsPerUnit

    private let background = GraphicsContext.Shading.color(Tokens.dark.background)
    private let letter = GraphicsContext.Shading.color(Tokens.dark.text)
    private let face = GraphicsContext.Shading.color(Tokens.dark.accent)

    init(pose: OpeningPose, raise: CGFloat) {
        self.pose = pose
        self.raise = raise
    }

    /// The whole screen, with the logo in it.
    func draw(in context: GraphicsContext, size: CGSize) {
        let screen = CGRect(origin: .zero, size: size)
        let unit = scale * pose.zoom
        let corner = CGPoint(x: size.width / 2 - Mark.middle * unit, y: size.height / 2 - raise - Mark.middle * unit)
        guard pose.hole > 0 else {
            cover(screen, at: corner, unit: unit, in: context)
            return
        }
        // The logo grows around its pupil, which stays where it is.
        let eye = CGPoint(
            x: corner.x + (Mark.faceLeft + pupil.x) * unit, y: corner.y + (Mark.faceMiddle + pupil.y) * unit
        )
        let small = Mark.pupilRadius * unit
        let farthest = hypot(max(eye.x, size.width - eye.x), max(eye.y, size.height - eye.y)) + 4 * scale
        let growth = pow(farthest / small, pose.hole)
        var around = context
        if pose.app > 0 {
            // The app fades in under the whole cover and not only in the hole, or the hole's edge would show.
            var veil = context
            veil.opacity = 1 - pose.app
            veil.fill(Path(screen), with: background)
            around.clip(to: circle(eye, small * growth), options: .inverse)
        }
        cover(
            screen, at: CGPoint(x: eye.x - (eye.x - corner.x) * growth, y: eye.y - (eye.y - corner.y) * growth),
            unit: unit * growth, in: around
        )
    }

    private func cover(_ screen: CGRect, at corner: CGPoint, unit: CGFloat, in context: GraphicsContext) {
        context.fill(Path(screen), with: background)
        guard pose.dim < 1, unit > 0 else { return }
        var logo = context
        logo.translateBy(x: corner.x, y: corner.y)
        logo.scaleBy(x: unit, y: unit)
        if pose.face > 0 { drawFace(in: logo) }
        logo.fill(wallAndFoot, with: letter)
        if pose.dim > 0 {
            var shade = context
            shade.opacity = pose.dim
            shade.fill(Path(screen), with: background)
        }
    }

    private func drawFace(in context: GraphicsContext) {
        // Nothing of it is seen left of the wall or under the floor.
        var seen = context
        seen.clip(to: Path(CGRect(x: Mark.wall, y: -Mark.middle, width: 400, height: Mark.floor + Mark.middle)))
        let left = Mark.faceLeft + (pose.face - 1) * Mark.faceWay
        var half = Path()
        half.addArc(
            center: CGPoint(x: left, y: Mark.faceMiddle), radius: Mark.faceRadius, startAngle: .degrees(-90),
            endAngle: .degrees(90), clockwise: false
        )
        half.closeSubpath()
        seen.fill(half, with: face)

        let eye = CGPoint(x: left + Mark.eyeX, y: Mark.faceMiddle + Mark.eyeY)
        seen.translateBy(x: 0, y: eye.y)
        seen.scaleBy(x: 1, y: pose.lid)
        seen.translateBy(x: 0, y: -eye.y)
        seen.fill(circle(eye, Mark.eyeRadius), with: letter)
        seen.fill(
            circle(CGPoint(x: left + pupil.x, y: Mark.faceMiddle + pupil.y), Mark.pupilRadius), with: background
        )
    }

    /// One shape, so that no seam shows between its parts.
    private var wallAndFoot: Path {
        let top = Mark.floor + (Mark.top - Mark.floor) * pose.top
        let right = Mark.wall + (Mark.right - Mark.wall) * pose.foot
        let corner = CGSize(width: Mark.corner, height: Mark.corner)
        var path = Path()
        path.addRoundedRect(
            in: CGRect(x: Mark.left, y: top, width: Mark.thick, height: Mark.bottom - top), cornerSize: corner,
            style: .circular
        )
        path.addRoundedRect(
            in: CGRect(x: Mark.left, y: Mark.floor, width: right - Mark.left, height: Mark.thick), cornerSize: corner,
            style: .circular
        )
        // The bend between the two is only as round as they are long.
        let round = min(Mark.gap, Mark.floor - top - Mark.corner, right - Mark.wall - Mark.corner)
        guard round > 0 else { return path }
        path.move(to: CGPoint(x: Mark.wall - 1, y: Mark.floor + 1))
        path.addLine(to: CGPoint(x: Mark.wall - 1, y: Mark.floor - round))
        path.addLine(to: CGPoint(x: Mark.wall, y: Mark.floor - round))
        path.addArc(
            center: CGPoint(x: Mark.wall + round, y: Mark.floor - round), radius: round, startAngle: .degrees(180),
            endAngle: .degrees(90), clockwise: true
        )
        path.addLine(to: CGPoint(x: Mark.wall + round, y: Mark.floor + 1))
        path.closeSubpath()
        return path
    }

    /// The middle of the pupil, from the middle of the face's flat side.
    private var pupil: CGPoint {
        CGPoint(x: Mark.eyeX + pose.lookX * Mark.pupilWay, y: Mark.eyeY + pose.lookY * Mark.pupilWay)
    }

    private func circle(_ middle: CGPoint, _ radius: CGFloat) -> Path {
        Path(ellipseIn: CGRect(x: middle.x - radius, y: middle.y - radius, width: radius * 2, height: radius * 2))
    }
}
