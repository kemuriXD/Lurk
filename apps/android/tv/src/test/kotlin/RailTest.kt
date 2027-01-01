package io.github.kemurixd.lurk.android.tv

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The menu beside the pages: where its button to sign in and its rows stand. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class RailTest {
    @get:Rule
    val compose = createComposeRule()

    private val tv = TvScreen(compose)

    private fun place(name: String): DpRect = compose.onNodeWithContentDescription(name).getUnclippedBoundsInRoot()

    @Test
    fun signInIsAsWideAsTheRows() {
        tv.open()
        assertEquals(DpRect(29.dp, 30.dp, 73.dp, 74.dp), place("Sign in"))

        tv.press(Key.DirectionLeft)
        compose.waitForIdle()
        assertEquals(DpRect(29.dp, 30.dp, 281.dp, 74.dp), place("Sign in"))
        val row = place("Browse")
        assertEquals(29.dp, row.left)
        assertEquals(281.dp, row.right)
        assertEquals(44.dp, row.bottom - row.top)
    }

    /** What the focus adds lies outside, and the button keeps its dark ground. */
    @Test
    fun withTheFocusSignInGetsALineAroundIt() {
        var focused by mutableStateOf(false)
        compose.setContent {
            LurkTheme {
                Box(Modifier.background(Color.Black).padding(10.dp)) { SignIn(open = { 1f }, focused = { focused }) }
            }
        }

        fun colorAt(
            x: Dp,
            y: Dp,
        ) = with(compose.density) { compose.onRoot().captureToImage().toPixelMap()[x.roundToPx(), y.roundToPx()] }
        val inside = colorAt(200.dp, 32.dp)
        assertEquals(Color.Black, colorAt(200.dp, 9.dp))

        focused = true
        compose.waitForIdle()
        assertEquals(Color(0xFFF4F5F7), colorAt(200.dp, 9.dp))
        assertEquals(Color(0xFFF4F5F7), colorAt(200.dp, 8.dp))
        assertEquals(Color.Black, colorAt(200.dp, 7.dp))
        assertEquals(inside, colorAt(200.dp, 32.dp))
        assertTrue("$inside", inside.luminance() < 0.02f)
    }
}
