package io.github.kemurixd.lurk.android.phone.watch

import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp

/** As bright as the quietest letters are, and brighter than anything they stand on over black. */
private const val INK = 0.2f

/**
 * How well white letters and icons can be read on a page: found in its picture [onBlack], where they are all that is
 * bright, and compared with the ground beside them in the same picture [onWhite].
 */
internal class Contrast(
    private val onBlack: PixelMap,
    private val onWhite: PixelMap,
    private val density: Density,
) {
    /** The lowest contrast of a line of pixels through what is drawn in [place]. */
    fun of(place: DpRect): Float =
        with(density) {
            val rows = place.top.roundToPx() until place.bottom.roundToPx()
            val columns = place.left.roundToPx() until place.right.roundToPx()
            val ink = rows.flatMap { y -> columns.filter { x -> onBlack[x, y].luminance() > INK }.map { x -> x to y } }
            val color = ink.maxOf { (x, y) -> onBlack[x, y].luminance() }
            val beside =
                listOf(ink.minOf { it.first } - BESIDE.roundToPx(), ink.maxOf { it.first } + BESIDE.roundToPx())
            val ground = ink.map { it.second }.distinct().maxOf { y -> beside.maxOf { x -> onWhite[x, y].luminance() } }
            (color + 0.05f) / (ground + 0.05f)
        }

    /** What stands in [place] one beside the other, with at least [gap] between them. */
    fun parts(
        place: DpRect,
        gap: Dp = 4.dp,
    ): List<DpRect> =
        with(density) {
            val rows = place.top.roundToPx() until place.bottom.roundToPx()
            val columns =
                (place.left.roundToPx() until place.right.roundToPx())
                    .filter { x -> rows.any { y -> onBlack[x, y].luminance() > INK } }
            val parts = mutableListOf<IntRange>()
            columns.forEach { x ->
                val last = parts.lastOrNull()
                if (last == null ||
                    x - last.last > gap.roundToPx()
                ) {
                    parts += x..x
                } else {
                    parts[parts.lastIndex] = last.first..x
                }
            }
            parts.map { DpRect(it.first.toDp(), place.top, (it.last + 1).toDp(), place.bottom) }
        }

    private companion object {
        val BESIDE = 2.dp
    }
}
