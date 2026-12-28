package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow

// The logo in its box of 120, with the numbers of its drawing.
private const val MIDDLE = 60f
private const val LEFT = 9.287f
private const val TOP = 0.835f
private const val RIGHT = 110.713f
private const val BOTTOM = 119.165f
private const val THICK = 27.5f
private const val CORNER = 0.4286f * THICK

/** The wall's right edge and the foot's top edge, with the gap that is left between them and the face. */
private const val WALL = LEFT + THICK
private const val FLOOR = BOTTOM - THICK
private const val GAP = 8.45f

private const val FACE_LEFT = WALL + GAP
private const val FACE_TOP = 6.47f
private const val FACE_RADIUS = (FLOOR - 11.27f - FACE_TOP) / 2
private const val FACE_MIDDLE = FACE_TOP + FACE_RADIUS

// The eye was drawn for a face with a radius of 30.99 and grows with it.
private const val EYE_SCALE = FACE_RADIUS / 30.99f
private const val EYE_X = 15.6f * EYE_SCALE
private const val EYE_Y = -3.63f * EYE_SCALE
private const val EYE_RADIUS = 9.39f * EYE_SCALE
private const val PUPIL_RADIUS = 4.565f * EYE_SCALE
private const val PUPIL_WAY = 4.82f * EYE_SCALE

/** From where the face starts, to be hidden by the wall. */
private const val FACE_WAY = FACE_RADIUS + GAP + 1

private const val HALF_TURN = 180f
private const val QUARTER_TURN = 90f

/** How far past the farthest corner of the screen the pupil opens. */
private val PAST_CORNER = 4.dp

/** Draws the opening. The colours are the logo's own, whatever the app is set to. */
internal class OpeningDrawing(
    private val background: Color,
    private val letter: Color,
    private val face: Color,
) {
    private val pupil = Path()
    private val bend = Path()

    /** The whole screen at the moment of [pose], with the logo [raise] above its middle. */
    fun DrawScope.draw(
        pose: OpeningPose,
        raise: Dp,
    ) {
        val unit = density * pose.zoom
        val left = center.x - MIDDLE * unit
        val top = center.y - raise.toPx() - MIDDLE * unit
        if (pose.hole <= 0f) {
            cover(pose, left, top, unit)
            return
        }
        // The logo grows around its pupil, which stays where it is.
        val x = left + (FACE_LEFT + pupilX(pose)) * unit
        val y = top + (FACE_MIDDLE + pupilY(pose)) * unit
        val small = PUPIL_RADIUS * unit
        val farthest = hypot(max(x, size.width - x), max(y, size.height - y)) + PAST_CORNER.toPx()
        val growth = (farthest / small).pow(pose.hole)
        val grownLeft = x - (x - left) * growth
        val grownTop = y - (y - top) * growth
        if (pose.page <= 0f) {
            // No hole yet: even one that is filled again lets the page show around its edge.
            cover(pose, grownLeft, grownTop, unit * growth)
            return
        }
        // Over the whole screen, so that the fade has no edge of its own.
        if (pose.page < 1f) drawRect(background, alpha = 1 - pose.page)
        pupil.rewind()
        pupil.addOval(Rect(Offset(x, y), small * growth))
        clipPath(pupil, ClipOp.Difference) { cover(pose, grownLeft, grownTop, unit * growth) }
    }

    private fun DrawScope.cover(
        pose: OpeningPose,
        left: Float,
        top: Float,
        unit: Float,
    ) {
        drawRect(background)
        if (pose.dim >= 1f || unit <= 0f) return
        withTransform({
            translate(left, top)
            scale(unit, unit, Offset.Zero)
        }) {
            if (pose.face > 0f) face(pose)
            letter(pose)
        }
        if (pose.dim > 0f) drawRect(background, alpha = pose.dim)
    }

    private fun DrawScope.face(pose: OpeningPose) {
        // Nothing of it is seen left of the wall or under the floor.
        clipRect(WALL, -MIDDLE, WALL + 2 * RIGHT, FLOOR) {
            val x = FACE_LEFT + (pose.face - 1) * FACE_WAY
            drawArc(
                face,
                startAngle = -QUARTER_TURN,
                sweepAngle = HALF_TURN,
                useCenter = true,
                topLeft = Offset(x - FACE_RADIUS, FACE_TOP),
                size = Size(2 * FACE_RADIUS, 2 * FACE_RADIUS),
            )
            val eye = Offset(x + EYE_X, FACE_MIDDLE + EYE_Y)
            scale(1f, pose.lid, eye) {
                drawCircle(letter, EYE_RADIUS, eye)
                drawCircle(background, PUPIL_RADIUS, Offset(x + pupilX(pose), FACE_MIDDLE + pupilY(pose)))
            }
        }
    }

    private fun DrawScope.letter(pose: OpeningPose) {
        val top = FLOOR + (TOP - FLOOR) * pose.top
        val right = WALL + (RIGHT - WALL) * pose.foot
        val corner = CornerRadius(CORNER)
        drawRoundRect(letter, Offset(LEFT, top), Size(THICK, BOTTOM - top), corner)
        drawRoundRect(letter, Offset(LEFT, FLOOR), Size(right - LEFT, THICK), corner)
        // The bend between the two is only as round as they are long.
        val round = minOf(GAP, FLOOR - top - CORNER, right - WALL - CORNER)
        if (round <= 0f) return
        with(bend) {
            rewind()
            moveTo(WALL - 1, FLOOR + 1)
            lineTo(WALL - 1, FLOOR - round)
            lineTo(WALL, FLOOR - round)
            arcTo(
                Rect(Offset(WALL + round, FLOOR - round), round),
                startAngleDegrees = HALF_TURN,
                sweepAngleDegrees = -QUARTER_TURN,
                forceMoveTo = false,
            )
            lineTo(WALL + round, FLOOR + 1)
            close()
        }
        drawPath(bend, letter)
    }

    private fun pupilX(pose: OpeningPose) = EYE_X + pose.lookX * PUPIL_WAY

    private fun pupilY(pose: OpeningPose) = EYE_Y + pose.lookY * PUPIL_WAY
}
