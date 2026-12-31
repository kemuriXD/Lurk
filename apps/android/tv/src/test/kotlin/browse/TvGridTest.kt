package io.github.kemurixd.lurk.android.tv.browse

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.Press
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.TV
import io.github.kemurixd.lurk.android.tv.TvScreen
import io.github.kemurixd.lurk.android.tv.card
import io.github.kemurixd.lurk.android.tv.live
import io.github.kemurixd.lurk.android.tv.noList
import io.github.kemurixd.lurk.feature.browse.LivePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvGridTest {
    @get:Rule
    val compose = createComposeRule()

    private val tv = TvScreen(compose)

    private fun Bitmap.at(
        x: Float,
        y: Float,
    ) = with(compose.density) { getColor((x * density).toInt(), (y * density).toInt()).red() }

    /** The picture is 256 by 144 and grows by 8%, with a line of 3 around it that grows too. */
    private fun assertWhole(column: Int) {
        val screen = compose.onRoot().captureToImage().asAndroidBitmap()
        val left = 112f + 272 * column
        val middle = left + 128
        assertEquals("above", 1f, screen.at(middle, 92 - 5.76f - 1.6f), 0.02f)
        assertEquals("below", 1f, screen.at(middle, 92 + 144 + 5.76f + 1.6f), 0.02f)
        assertEquals("left", 1f, screen.at(left - 10.24f - 1.6f, 164f), 0.02f)
        assertEquals("right", 1f, screen.at(left + 256 + 10.24f + 1.6f, 164f), 0.02f)
    }

    @Test
    fun nothingCutsTheChosenCard() {
        tv.open(live(120))
        repeat(3) {
            assertWhole(it)
            tv.press(Key.DirectionRight)
        }
        tv.press(Key.DirectionDown, times = 4)
        assertWhole(2)
    }

    /** Nothing may jump when the cards come: each grey picture lies exactly where one of theirs will be. */
    @Test
    fun theGreyShapesStandWhereTheCardsCome() {
        tv.open(noList(LivePage.Loading))
        val screen = compose.onRoot().captureToImage().asAndroidBitmap()
        val space = SpaceTokens.Tv

        fun isGrey(
            x: Dp,
            y: Dp,
        ) = screen.at(x.value, y.value) > Tokens.dark.background.red + 0.02f
        tv.show(live())
        repeat(6) {
            val left = tv.left(card(it)).dp
            val top = tv.top(it).dp
            val right = left + space.pictureWidth
            val bottom = top + space.pictureHeight
            val middle = left + space.pictureWidth / 2
            val half = top + space.pictureHeight / 2
            if (it == 0) return@repeat // It has the focus and has grown.
            assertTrue("card $it", isGrey(left + 1.dp, half) && isGrey(right - 1.dp, half))
            assertTrue("card $it", isGrey(middle, top + 1.dp) && isGrey(middle, bottom - 1.dp))
            assertFalse("beside card $it", isGrey(left - 1.dp, half) || isGrey(right + 1.dp, half))
            assertFalse("above or below card $it", isGrey(middle, top - 1.dp) || isGrey(middle, bottom + 1.dp))
        }
    }

    @Test
    fun aCardGivesWayWhileTheButtonIsHeldDown() {
        tv.open()
        val before = tv.width(card(0))
        compose.onRoot().performKeyInput {
            keyDown(Key.DirectionCenter)
            advanceEventTime(300)
        }
        assertEquals(Press.CARD, tv.width(card(0)) / before, 0.002f)
        assertEquals(before, tv.width(card(1)), 0f)
        compose.onRoot().performKeyInput { keyUp(Key.DirectionCenter) }
        compose.waitForIdle()
        assertEquals(before, tv.width(card(0)), 0.1f)
    }
}
