package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import android.provider.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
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
class OpeningTest {
    @get:Rule
    val compose = createComposeRule()

    @Composable
    private fun Content(
        raise: Dp = 0.dp,
        onEnd: () -> Unit = {},
    ) {
        LurkTheme { WithOpening(raise = raise, onEnd = onEnd) { Text("the lists") } }
    }

    @Test
    fun theOpeningIsGoneWithinASecondAndThePagesLoadUnderItFromTheStart() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Content() }
        compose.mainClock.advanceTimeByFrame()

        compose.onNodeWithTag(OpeningTags.OPENING).assertExists()
        compose.onNodeWithText("the lists").assertExists()

        compose.mainClock.advanceTimeBy(1_000)

        compose.onNodeWithTag(OpeningTags.OPENING).assertDoesNotExist()
    }

    @Test
    fun itDoesNotPlayAgainAfterARotation() {
        val screen = StateRestorationTester(compose)
        screen.setContent { Content() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.mainClock.autoAdvance = false

        screen.emulateSavedInstanceStateRestore()
        compose.mainClock.advanceTimeByFrame()

        compose.onNodeWithTag(OpeningTags.OPENING).assertDoesNotExist()
        compose.onNodeWithText("the lists").assertExists()
    }

    @Test
    fun onAPhoneTheLogoStandsWhereTheSystemsPictureHasIt() = assertLogoIsAboveTheMiddleBy(28.5f)

    @Test
    fun onATvItStandsInTheMiddle() = assertLogoIsAboveTheMiddleBy(0f)

    private fun assertLogoIsAboveTheMiddleBy(raise: Float) {
        compose.mainClock.autoAdvance = false
        compose.setContent { Content(raise.dp) }
        compose.mainClock.advanceTimeByFrame()

        val logo = compose.onNodeWithTag(OpeningTags.LOGO, useUnmergedTree = true).getBoundsInRoot()
        val screen = compose.onRoot().getBoundsInRoot()
        assertEquals((screen.right / 2).value, ((logo.left + logo.right) / 2).value, 1f)
        assertEquals(screen.bottom.value / 2 - raise, ((logo.top + logo.bottom) / 2).value, 1f)
    }

    @Test
    fun itTellsWhenThePagesCanBeSeenAlsoWhenItHasPlayedBefore() {
        var ends = 0
        val screen = StateRestorationTester(compose)
        compose.mainClock.autoAdvance = false
        screen.setContent { Content(onEnd = { ends++ }) }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(0, ends)

        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1, ends)

        compose.mainClock.autoAdvance = true
        screen.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertEquals(2, ends)
    }

    @Test
    fun withMotionReducedItStaysStillAndStillEnds() {
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        compose.mainClock.autoAdvance = false
        compose.setContent { Content() }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag(OpeningTags.OPENING).assertExists()

        compose.mainClock.advanceTimeBy(1_000)

        compose.onNodeWithTag(OpeningTags.OPENING).assertDoesNotExist()
    }
}
