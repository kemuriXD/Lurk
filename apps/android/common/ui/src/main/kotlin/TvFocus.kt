package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val LINE = 3.dp

/**
 * Shows the focus while [focused] says so. That is asked only while drawing, so that moving the focus composes nothing.
 * The [line] of an outline lies outside, [gap] away from what it is around, and covers nothing of it.
 */
fun Modifier.tvFocus(
    look: FocusLook,
    corner: Dp,
    color: Color = Color.White,
    gap: Dp = 0.dp,
    line: Dp = LINE,
    focused: () -> Boolean,
): Modifier =
    drawWithContent {
        if (look == FocusLook.FILL && focused()) drawRoundRect(color, cornerRadius = CornerRadius(corner.toPx()))
        drawContent()
        if (look == FocusLook.OUTLINE && focused()) {
            val width = line.toPx()
            val out = gap.toPx() + width / 2
            drawRoundRect(
                color,
                topLeft = Offset(-out, -out),
                size = Size(size.width + 2 * out, size.height + 2 * out),
                cornerRadius = CornerRadius(corner.toPx() + out),
                style = Stroke(width),
            )
        }
    }
