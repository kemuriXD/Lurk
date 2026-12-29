package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.feature.common.Feature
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
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class TabBarTest {
    @get:Rule
    val compose = createComposeRule()

    private val chosen = mutableListOf<Int>()

    private var selected by mutableIntStateOf(1)

    private fun show() {
        compose.setContent {
            LurkTheme {
                TabBar(
                    tabs =
                        listOf(
                            TabItem("Following", R.drawable.ic_heart),
                            TabItem("Browse", R.drawable.ic_grid),
                            TabItem("Search", R.drawable.ic_search, Feature.SEARCH),
                        ),
                    selected = selected,
                    onSelect = { chosen += it },
                    modifier = Modifier.width(372.dp).testTag("bar"),
                )
            }
        }
    }

    @Test
    fun itSaysWhereYouAre() {
        show()

        compose.onNodeWithText("Browse").assertIsSelected()
        compose.onNodeWithText("Following").assertIsNotSelected()
        compose.onNodeWithTag("bar").assertHeightIsEqualTo(68.dp)
        compose.onNodeWithText("Following").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun aPressOnAnotherTabChoosesIt() {
        show()

        compose.onNodeWithText("Following").performClick()

        assertEquals(listOf(0), chosen)
    }

    @Test
    fun aTabWhosePageComesLaterCannotBeChosen() {
        show()

        compose.onNodeWithText("Search").performClick()

        compose.onNodeWithText("Search").assertIsNotEnabled()
        assertEquals(emptyList<Int>(), chosen)
    }

    /** Whether the capsule lies under this place, in eighteenths of the bar's width: a tab is six of them. */
    private fun capsuleAt(place: Int): Boolean {
        val bar = compose.onNodeWithTag("bar").captureToImage().asAndroidBitmap()
        // Just under the upper edge of the tabs, where there is neither an icon nor a name.
        return bar.getPixel(bar.width * place / 18, 24) == Tokens.dark.surfaceHigh.toArgb()
    }

    private fun capsule() = (1..17).filter(::capsuleAt)

    @Test
    fun theCapsuleSlidesToTheChosenTab() {
        show()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        assertEquals((7..11).toList(), capsule())

        compose.runOnUiThread { selected = 0 }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(96)
        // The name says at once where you are.
        compose.onNodeWithText("Following").assertIsSelected()
        val onItsWay = capsule()
        assertTrue("$onItsWay", onItsWay.first() in 2..6 && onItsWay.last() in 6..10)

        compose.mainClock.advanceTimeBy(250 - 96 + 32)
        assertEquals((1..5).toList(), capsule())
    }
}
