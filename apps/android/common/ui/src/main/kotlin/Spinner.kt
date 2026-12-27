package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens

private const val FULL_TURN = 360f
private const val ARC = 270f
private const val TURN_MILLIS = 900

/**
 * Three quarters of a ring, going round, as drawn, with a line [stroke] wide. It stands still where the device asks
 * for less motion.
 */
@Composable
fun Spinner(
    modifier: Modifier = Modifier,
    stroke: Dp = 1.8.dp,
) {
    val turn by
        rememberInfiniteTransition("spinner").animateFloat(
            initialValue = 0f,
            targetValue = FULL_TURN,
            animationSpec = infiniteRepeatable(tween(TURN_MILLIS, easing = LinearEasing)),
            label = "turn",
        )
    val color = Tokens.color.accent
    Canvas(modifier.progressSemantics()) {
        // Read while drawing, so that turning composes nothing.
        rotate(turn) {
            drawArc(
                color,
                startAngle = 0f,
                sweepAngle = ARC,
                useCenter = false,
                style = Stroke(stroke.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}
