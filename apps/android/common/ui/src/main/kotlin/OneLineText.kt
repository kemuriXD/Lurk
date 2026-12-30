package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/**
 * A text on one line, which ends in dots where there is no more room.
 *
 * Arabic letters are joined, and the last one before the dots gets another shape, which can be wider. The system
 * measures without it, so the line may come out a letter's edge wider than its box, and would lose that much of its
 * first letter. Such a line is drawn that little bit narrower instead. Other texts are left alone and cost no more than
 * any text.
 */
@Composable
fun OneLineText(
    text: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val isJoined = remember(text) { text.any { it in JOINED || it in JOINED_FORMS } }
    val line = remember(isJoined) { if (isJoined) Line() else null }
    Text(
        text,
        if (line == null) modifier else modifier.drawWithContent { draw(line, color) },
        color = color,
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = line?.let { { laidOut -> it.laidOut = laidOut } },
    )
}

/** Arabic, Syriac and the like, and the shapes of Arabic letters that have places of their own. */
private val JOINED = '\u0600'..'\u08FF'
private val JOINED_FORMS = '\uFB50'..'\uFEFC'

private class Line {
    var laidOut: TextLayoutResult? = null
}

private fun ContentDrawScope.draw(
    line: Line,
    color: Color,
) {
    val text = line.laidOut
    val width = text?.getLineRight(0) ?: 0f
    if (text == null || width <= size.width) {
        drawContent()
    } else {
        scale(size.width / width, 1f, pivot = Offset.Zero) { text.multiParagraph.paint(drawContext.canvas, color) }
    }
}
