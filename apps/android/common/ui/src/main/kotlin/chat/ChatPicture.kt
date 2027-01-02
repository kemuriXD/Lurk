package io.github.kemurixd.lurk.android.common.ui.chat

import android.graphics.Rect
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.Look
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureKey
import io.github.kemurixd.lurk.feature.chat.ChatPicture
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import kotlin.math.min
import kotlin.math.roundToInt

/** An emote by itself, as large as fits, with what lies on top of it. It was asked for, so it isn't blurred. */
@Composable
fun EmotePicture(
    emote: ChatPiece.Emote,
    lines: ChatLines,
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
    most: Dp = 260.dp,
) {
    val look = if (lines.style.moves && !emote.flashing) Look.MOVING else Look.STILL
    Pictures(listOf(emote.picture) + emote.overlays.map { it.picture }, look, lines, height, most, modifier)
}

/** A badge by itself. */
@Composable
fun BadgePicture(
    picture: ChatPicture,
    lines: ChatLines,
    modifier: Modifier = Modifier,
    size: Dp = 17.dp,
) = Pictures(listOf(picture), Look.STILL, lines, size, size, modifier)

@Composable
private fun Pictures(
    pictures: List<ChatPicture>,
    look: Look,
    lines: ChatLines,
    height: Dp,
    most: Dp,
    modifier: Modifier = Modifier,
) {
    val first = pictures.first()
    val scale = min(height.value / first.height.coerceAtLeast(1), most.value / first.width.coerceAtLeast(1))
    val density = LocalDensity.current
    val wide = (first.width * scale).dp
    val high = (first.height * scale).dp
    val set =
        remember(pictures, look, scale, density) {
            val (width, all) = with(density) { wide.roundToPx() to high.roundToPx() }
            val placed = pictures.map { it.inMiddleOf(width, all, scale * density.density, look) }
            SetRow(width, all, null, emptyList(), emptyList(), placed, description = "")
        }
    AndroidView(
        factory = { RowView(it, lines.pictures, lines.clock) },
        modifier = modifier.size(wide, high),
        onRelease = RowView::rest,
        update = {
            it.show(set, gap = 0)
            it.start()
        },
    )
}

private fun ChatPicture.inMiddleOf(
    width: Int,
    height: Int,
    scale: Float,
    look: Look,
): SetRow.SetPicture {
    val wide = (this.width * scale).roundToInt()
    val high = (this.height * scale).roundToInt()
    val left = (width - wide) / 2
    val top = (height - high) / 2
    return SetRow.SetPicture(
        PictureKey(urlFor(high), wide, high, look),
        Rect(left, top, left + wide, top + high),
    )
}
