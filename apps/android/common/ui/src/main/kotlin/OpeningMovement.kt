package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing

/** How long the opening takes, up to the moment nothing of it is left. */
internal const val OPENING_MILLIS = 1_450

/** When the pupil starts to widen. The page under it is built by then, and seen a little later. */
internal const val PUPIL_OPENS_MILLIS = 960

/** How far the pupil sits from the middle of the eye in the logo itself, as a share of the way it can go. */
internal const val LOOK_X = 0.54f
internal const val LOOK_Y = 0.43f

// The curves of the drawing. Two of them go a little past their end and come back.
private val Soft = CubicBezierEasing(0.3f, 1.25f, 0.5f, 1f)
private val Pop = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
private val Turn = CubicBezierEasing(0.6f, 0f, 0.25f, 1f)
private val Open = CubicBezierEasing(0.6f, 0f, 0.7f, 0.6f)

/** A [value] that is reached at [millis], along [curve] from the step before. */
private class Step(
    val millis: Int,
    val value: Float,
    val curve: Easing = LinearEasing,
)

private class Track(
    private vararg val steps: Step,
) {
    fun at(millis: Float): Float {
        val next = steps.indexOfFirst { millis < it.millis }
        // Before the first step and after the last one it stands still.
        if (next <= 0) return (if (next == 0) steps.first() else steps.last()).value
        val from = steps[next - 1]
        val to = steps[next]
        val way = to.curve.transform((millis - from.millis) / (to.millis - from.millis))
        return from.value + (to.value - from.value) * way
    }
}

private val Zoom = Track(Step(0, 0f), Step(130, 1f, Soft))
private val Top = Track(Step(90, 0f), Step(370, 1f, Soft))
private val Foot = Track(Step(250, 0f), Step(530, 1f, Soft))
private val Face = Track(Step(530, 0f), Step(790, 1f, Pop))
private val LookX = Track(Step(530, 1f), Step(770, 1f), Step(930, 0f, Turn))
private val LookY = Track(Step(770, LOOK_Y), Step(930, 0f, Turn))
private val Lid = Track(Step(800, 1f), Step(845, 0.1f), Step(875, 0.1f), Step(930, 1f))
private val Hole = Track(Step(PUPIL_OPENS_MILLIS, 0f), Step(OPENING_MILLIS, 1f, Open))
private val Dim = Track(Step(1_090, 0f), Step(1_245, 1f))
private val Page = Track(Step(1_245, 0f), Step(1_365, 1f))

/**
 * How the logo stands at one moment of the opening; at first, finished and at rest. It is moved rather than made anew,
 * so that a frame leaves nothing to clean up.
 */
internal class OpeningPose {
    /** The size of the whole logo. */
    var zoom = 1f
        private set

    /** How much of the wall is up, and how much of the foot is rolled out. */
    var top = 1f
        private set
    var foot = 1f
        private set

    /** 0 while the face is behind the wall, 1 once it is out. */
    var face = 1f
        private set

    /** Where the pupil is on its way from the middle of the eye. */
    var lookX = LOOK_X
        private set
    var lookY = LOOK_Y
        private set

    /** How far the eye is open. */
    var lid = 1f
        private set

    /** 0 while the pupil is a pupil, 1 once it is so wide that it takes up the whole screen. */
    var hole = 0f
        private set

    /** How far the logo around the pupil has gone dark. */
    var dim = 0f
        private set

    /** How far the app has come up in the pupil, which is solid while this is 0. */
    var page = 0f
        private set

    fun moveTo(millis: Float) {
        zoom = Zoom.at(millis)
        top = Top.at(millis)
        foot = Foot.at(millis)
        face = Face.at(millis)
        lookX = LookX.at(millis)
        lookY = LookY.at(millis)
        lid = Lid.at(millis)
        hole = Hole.at(millis)
        dim = Dim.at(millis)
        page = Page.at(millis)
    }
}
