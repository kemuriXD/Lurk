package io.github.kemurixd.lurk.android.phone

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
    private fun Content() {
        LurkTheme { WithOpening { Text("the lists") } }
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
    fun theLogoStandsWhereTheSystemPictureHasIt() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Content() }
        compose.mainClock.advanceTimeByFrame()

        val logo = compose.onNodeWithTag(OpeningTags.LOGO, useUnmergedTree = true).getBoundsInRoot()
        val screen = compose.onRoot().getBoundsInRoot()
        // The drawings put the logo's square 35.5 above the middle of the screen. It is 7 lower here, because the
        // system's picture would cut off the letter's corner any higher.
        assertEquals((screen.right / 2).value, ((logo.left + logo.right) / 2).value, 1f)
        assertEquals((screen.bottom / 2 - 28.5.dp).value, ((logo.top + logo.bottom) / 2).value, 1f)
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
