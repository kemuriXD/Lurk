package io.github.kemurixd.lurk.android.tv

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Not every TV says that it is 960 by 540, and some have larger text set. What is on the screen stays the same. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w1280dp-h720dp-land-television-xhdpi")
class DesignSizeTest {
    @get:Rule
    val compose = createComposeRule()

    private val tv = TvScreen(compose)

    @Test
    fun aTvThatCallsItselfLargerShowsTheSame() {
        RuntimeEnvironment.setFontScale(1.5f)
        tv.model.show(live())
        compose.setContent { LurkTheme { TvRoot(tv.model, follow = {}, now = NOW::toEpochMilliseconds) {} } }
        compose.waitForIdle()

        // In pixels: what is inside counts its own dp.
        val screen = compose.onRoot().fetchSemanticsNode().size
        val node = compose.onNodeWithTag(card(5).tag).fetchSemanticsNode()
        assertEquals((112 + 204) / 960f, node.positionInRoot.x / screen.width, 0.001f)
        assertEquals((92 + 175) / 540f, node.positionInRoot.y / screen.height, 0.001f)
        assertEquals(151 / 540f, node.size.height.toFloat() / screen.height, 0.001f)
    }
}
