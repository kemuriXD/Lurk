package io.github.kemurixd.lurk.android.phone

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import org.junit.Assert.assertEquals
import kotlin.math.abs

internal val TwitchOnDark = Color(0xFFA970FF)
internal val TwitchOnLight = Color(0xFF9146FF)
internal val KickOnDark = Color(0xFF53FC18)
internal val KickOnLight = Color(0xFF1F9A00)

private const val HAIR = 0.01f

/** The tip of the Twitch logo is too thin to have its full colour. */
private const val TIP = 1.1f

/**
 * The colours of the logos that can be seen, each with how high it is drawn in dp. The soft edge of a logo has a few
 * points in the other colour of its service, so the one with more of them counts.
 */
internal fun ImageBitmap.logos(density: Float): Map<Color, Float> =
    listOf(TwitchOnDark to TwitchOnLight, KickOnDark to KickOnLight)
        .map { (dark, light) -> listOf(dark, light).associateWith(rowsIn()).maxBy { it.value.size } }
        .filter { it.value.isNotEmpty() }
        .associate { (color, rows) -> color to (rows.last() - rows.first() + 1) / density }

internal fun assertLogos(
    expected: Map<Color, Float>,
    seen: Map<Color, Float>,
) {
    assertEquals(expected.keys, seen.keys)
    expected.forEach { (color, height) -> assertEquals("$color", height, seen.getValue(color), TIP) }
}

/** The room in dp between what is seen of two logos beside each other. */
internal fun ImageBitmap.between(
    left: Color,
    right: Color,
    density: Float,
): Float {
    val picture = toPixelMap()

    fun columns(color: Color) = (0 until width).filter { x -> (0 until height).any { picture[x, it].isAlmost(color) } }
    return (columns(right).first() - columns(left).last() - 1) / density
}

/** Finds the row of each pixel in a colour, from the top down. */
private fun ImageBitmap.rowsIn(): (Color) -> List<Int> {
    val picture = toPixelMap()
    return { color ->
        (0 until height).flatMap { y ->
            (0 until width).filter { x -> picture[x, y].isAlmost(color) }.map { y }
        }
    }
}

private fun Color.isAlmost(other: Color): Boolean =
    maxOf(abs(red - other.red), abs(green - other.green), abs(blue - other.blue)) < HAIR
