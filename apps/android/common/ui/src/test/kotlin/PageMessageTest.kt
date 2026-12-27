package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class PageMessageTest {
    @get:Rule
    val compose = createComposeRule()

    private var pressed = 0

    private fun show() {
        compose.setContent {
            LurkTheme {
                PageMessage(
                    icon = R.drawable.ic_moon,
                    title = "It's quiet on Kick right now",
                    text = "Plenty of people are live on Twitch, though.",
                    button = "Watch Twitch instead",
                    onClick = { pressed++ },
                    modifier = Modifier.fillMaxSize().testTag("page"),
                )
            }
        }
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot()

    private fun assertNear(
        expected: Dp,
        actual: Dp,
        what: String,
    ) = assertEquals(what, expected.value, actual.value, 1f)

    @Test
    fun theGapsAreAllTheSameMeasuredFromTheLetters() {
        show()

        assertNear(22.dp, bounds(PageMessageTags.TITLE).top - bounds(PageMessageTags.ICON).bottom, "icon to title")
        assertNear(22.dp, bounds(PageMessageTags.TEXT).top - bounds(PageMessageTags.TITLE).bottom, "title to text")
        assertNear(22.dp, bounds(PageMessageTags.BUTTON).top - bounds(PageMessageTags.TEXT).bottom, "text to button")
        // The letters of one line of 22 and of 15 are 15.6 and 10.7 high.
        assertNear(15.6.dp, bounds(PageMessageTags.TITLE).let { it.bottom - it.top }, "title height")
        compose.onNodeWithTag(PageMessageTags.BUTTON, useUnmergedTree = true).assertHeightIsEqualTo(56.dp)
    }

    @Test
    fun itSitsInTheMiddleOfTheSpaceItIsGiven() {
        show()

        val page = bounds("page")
        val top = bounds(PageMessageTags.ICON).top - page.top
        val bottom = page.bottom - bounds(PageMessageTags.BUTTON).bottom
        assertNear(top, bottom, "above and below")
    }

    @Test
    fun theButtonDoesItsJob() {
        show()

        compose.onNodeWithTag(PageMessageTags.BUTTON, useUnmergedTree = true).performClick()

        assertEquals(1, pressed)
    }
}
