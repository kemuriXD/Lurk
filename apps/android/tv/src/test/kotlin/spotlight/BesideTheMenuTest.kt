package io.github.kemurixd.lurk.android.tv.spotlight

import android.app.Application
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.tv.Pictured
import io.github.kemurixd.lurk.android.tv.TV
import io.github.kemurixd.lurk.android.tv.TvScreen
import io.github.kemurixd.lurk.android.tv.inRow
import io.github.kemurixd.lurk.android.tv.tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

private const val MENU_ENDS = 74
private const val MIDDLE_OF_THE_PICTURES = 403

/** What of a card's brightness may come or go from one dp to the next. A hard edge is all of it at once. */
private const val SOFT = 0.25f

/** The cards that slide away to the left are seen until the menu, and disappear there without an edge. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class BesideTheMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private val tv = TvScreen(compose)

    /** The brightness of every dp from the menu to [end] through the middle of the pictures. */
    private fun line(end: Int): List<Float> {
        val picture: PixelMap = compose.onRoot().captureToImage().toPixelMap()
        val scale = compose.density.density
        return (MENU_ENDS..end).map { x ->
            picture[(x * scale).toInt(), (MIDDLE_OF_THE_PICTURES * scale).toInt()].luminance()
        }
    }

    private fun endOf(card: Int) =
        compose
            .onNodeWithTag(inRow(0, card).tag, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
            .right

    private fun assertFadesWhileSliding(
        key: Key,
        card: Int,
    ) {
        tv.press(key)
        var seen = 0
        repeat(20) { frame ->
            compose.mainClock.advanceTimeByFrame()
            val end = endOf(card)
            if (end in (MENU_ENDS + 30).dp..360.dp) {
                val line = line(end.value.toInt() - 1)
                val card = line.last()
                val steepest = line.zipWithNext { a, b -> abs(a - b) }.max() / (card - line.first())
                assertTrue("frame $frame, card ends at $end: $steepest", steepest <= SOFT)
                seen++
            }
        }
        assertTrue("seen in $seen frames", seen >= 3)
    }

    @Test
    fun aCardFadesOutOnItsWayAndInOnItsWayBack() {
        tv.openSpotlight { Pictured(it) }
        tv.press(Key.DirectionDown)
        tv.press(Key.DirectionRight, times = 2)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        assertFadesWhileSliding(Key.DirectionRight, card = 0)
        compose.mainClock.advanceTimeBy(1_000)
        tv.press(Key.DirectionLeft, times = 2)
        compose.mainClock.advanceTimeBy(1_000)
        assertFadesWhileSliding(Key.DirectionLeft, card = 0)
    }

    @Test
    fun atRestNothingOfItIsLeft() {
        tv.openSpotlight { Pictured(it) }
        tv.press(Key.DirectionDown)
        tv.press(Key.DirectionRight, times = 5)
        compose.waitForIdle()

        val before = line(97)
        assertEquals("$before", 0f, before.max() - before.min(), 0.002f)
    }
}
