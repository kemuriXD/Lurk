package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val TURN_MILLIS = 200

/**
 * Pause while [playing], play otherwise. The two bars turn into the two halves of the triangle and back; a press on
 * the way turns them round where they are. It says nothing to a screen reader.
 */
@Composable
fun PlayPauseIcon(
    playing: Boolean,
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val target = if (playing) 0f else 1f
    val progress = remember { Animatable(target) }
    LaunchedEffect(target) {
        val millis = (TURN_MILLIS * abs(target - progress.value)).roundToInt()
        progress.animateTo(target, tween(millis, easing = LinearEasing))
    }
    Spacer(
        modifier.size(size).drawWithCache {
            val path = playPausePath(progress.value, this.size.minDimension)
            onDrawBehind { drawPath(path, tint) }
        },
    )
}

/** The icon is drawn in this many parts each way. */
private const val PARTS = 44f
private const val MIDDLE = PARTS / 2
private const val ROUND = 0.8f

/** One half of the icon: where its sides are, and how far each reaches up and down from the middle. */
private class Half(
    val left: Float,
    val leftReach: Float,
    val right: Float,
    val rightReach: Float,
) {
    fun towards(
        other: Half,
        progress: Float,
    ) = Half(
        lerp(left, other.left, progress),
        lerp(leftReach, other.leftReach, progress),
        lerp(right, other.right, progress),
        lerp(rightReach, other.rightReach, progress),
    )
}

private val LeftBar = Half(left = 13f, leftReach = 11f, right = 19.6f, rightReach = 11f)
private val RightBar = Half(left = 24.4f, leftReach = 11f, right = 31f, rightReach = 11f)

// The halves of the triangle lie a little over each other, so that no line is seen between them.
private val Back = Half(left = 14.7f, leftReach = 11.47f, right = 24.6f, rightReach = 5.49f)
private val Tip = Half(left = 23.3f, leftReach = 6.28f, right = 32.5f, rightReach = 0.72f)

/** The outline at [progress] from pause, at 0, to play, at 1, in a square of [size]. */
fun playPausePath(
    progress: Float,
    size: Float,
): Path {
    val scale = size / PARTS
    val inner = ROUND * (1 - progress)
    return Path().apply {
        add(LeftBar.towards(Back, progress), leftRound = ROUND, rightRound = inner, scale)
        add(RightBar.towards(Tip, progress), leftRound = inner, rightRound = ROUND, scale)
    }
}

private fun Path.add(
    half: Half,
    leftRound: Float,
    rightRound: Float,
    scale: Float,
) {
    val corners =
        listOf(
            Offset(half.left, MIDDLE - half.leftReach) to leftRound,
            Offset(half.right, MIDDLE - half.rightReach) to rightRound,
            Offset(half.right, MIDDLE + half.rightReach) to rightRound,
            Offset(half.left, MIDDLE + half.leftReach) to leftRound,
        )
    corners.forEachIndexed { index, (corner, round) ->
        val before = corners[(index + corners.size - 1) % corners.size].first
        val after = corners[(index + 1) % corners.size].first
        val from = corner.cut(before, after, round) * scale
        val to = corner.cut(after, before, round) * scale
        if (index == 0) moveTo(from.x, from.y) else lineTo(from.x, from.y)
        quadraticTo(corner.x * scale, corner.y * scale, to.x, to.y)
    }
    close()
}

/** Where the rounding of this corner ends on the way to [next]: the sharper it is the further, but halfway at most. */
private fun Offset.cut(
    next: Offset,
    other: Offset,
    round: Float,
): Offset {
    val way = next - this
    val along = way / way.getDistance()
    val across = (other - this) / (other - this).getDistance()
    val cos = along.x * across.x + along.y * across.y
    val length = round * sqrt((1 + cos) / (1 - cos))
    return this + along * length.coerceAtMost(way.getDistance() / 2)
}
