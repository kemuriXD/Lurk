package io.github.kemurixd.lurk.android.phone.browse

import android.app.Application
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-mdpi")
class PageTabsTest {
    @get:Rule
    val compose = createComposeRule()

    private var selected by mutableIntStateOf(1)

    /** Where the middle of the line is, from the left. */
    private fun line(): Float {
        val tabs = compose.onNodeWithTag("tabs").captureToImage().asAndroidBitmap()
        val accent = Tokens.dark.accent.toArgb()
        val y = (0 until tabs.height).first { y -> (0 until tabs.width).any { tabs.getPixel(it, y) == accent } } + 1
        val drawn = (0 until tabs.width).filter { tabs.getPixel(it, y) == accent }
        assertEquals("the line is as long as ever", 44f, drawn.size.toFloat(), 1f)
        return (drawn.first() + drawn.last() + 1) / 2f
    }

    private fun middleOf(tab: String): Float =
        compose.onNodeWithText(tab).getBoundsInRoot().let { (it.left + it.right).value / 2 }

    @Test
    fun theLineSlidesToTheChosenPage() {
        compose.setContent { LurkTheme { PageTabs(Modifier.width(412.dp).testTag("tabs"), selected) } }
        compose.waitForIdle()
        assertEquals(middleOf("Live channels"), line(), 1f)

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { selected = 0 }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(112)
        val onItsWay = line()
        assertTrue("$onItsWay", onItsWay in middleOf("Categories") + 5..middleOf("Live channels") - 5)

        compose.mainClock.advanceTimeBy(250 - 112 + 32)
        assertEquals(middleOf("Categories"), line(), 1f)
    }
}
