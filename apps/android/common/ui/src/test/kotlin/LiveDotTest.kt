package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import android.provider.Settings
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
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
@Config(sdk = [35], application = Application::class)
class LiveDotTest {
    @get:Rule
    val compose = createComposeRule()

    private var composed = 0
    private var redrawn = 0
    private var drawn = 0

    private fun watchForTenSeconds(
        live: Boolean = true,
        moving: Boolean = true,
    ) {
        compose.setContent {
            LurkTheme { LiveDot(live, moving, DotProbe(composed = { composed++ }, redraw = { redrawn++ })) }
        }
        compose.waitForIdle()
        // From here the test moves the clock itself, so that ten seconds are ten seconds.
        compose.mainClock.autoAdvance = false
        redrawn = 0
        compose.mainClock.advanceTimeBy(TEN_SECONDS)
        compose.waitForIdle()
    }

    @Test
    fun aMovingDotIsRedrawnAboutTenTimesASecondAndNeverRecomposed() {
        watchForTenSeconds()

        assertTrue("redrawn $redrawn times", redrawn in 80..110)
        assertEquals(1, composed)
    }

    @Test
    fun withMotionReducedItIsNotRedrawn() {
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)

        watchForTenSeconds()

        assertEquals(0, redrawn)
    }

    @Test
    fun aDotThatIsToldToStayStillIsNotRedrawn() {
        watchForTenSeconds(moving = false)

        assertEquals(0, redrawn)
    }

    @Test
    fun aDotThatIsNotLiveIsNotRedrawn() {
        watchForTenSeconds(live = false)

        assertEquals(0, redrawn)
    }

    /** On older systems each layer that is recorded again costs a second frame, and a page has a dot on each card. */
    @Test
    fun aStepOfTheRingRecordsNothingAgain() {
        compose.mainClock.autoAdvance = false
        compose.setContent { LurkTheme { LiveDot(true, true, DotProbe({}, {}, drawn = { drawn++ })) } }
        compose.mainClock.advanceTimeBy(STEP)
        val before =
            compose
                .onRoot()
                .captureToImage()
                .toPixelMap()
                .buffer
        val drawnBefore = drawn

        compose.mainClock.advanceTimeBy(FIVE_STEPS)
        val after =
            compose
                .onRoot()
                .captureToImage()
                .toPixelMap()
                .buffer

        assertTrue("never drawn", drawnBefore > 0)
        assertFalse("the ring stands still", before.contentEquals(after))
        assertEquals(drawnBefore, drawn)
    }

    /** Only the ring goes with the beat. */
    @Test
    fun theDotItselfStaysAsItIs() {
        compose.mainClock.autoAdvance = false
        compose.setContent { LurkTheme { LiveDot(true, true, DotProbe({}, {}), size = 100.dp) } }
        repeat(20) {
            compose.mainClock.advanceTimeBy(STEP)
            val picture = compose.onRoot().captureToImage().toPixelMap()
            val middle = picture.height / 2
            // Just inside of its edge, which is a quarter of the whole away from the middle.
            assertEquals("step $it", Tokens.dark.live, picture[middle, middle])
            assertEquals("step $it", Tokens.dark.live, picture[middle + picture.height * 23 / 100, middle])
        }
    }

    private companion object {
        const val STEP = 100L
        const val FIVE_STEPS = 500L
        const val TEN_SECONDS = 10_000L
    }
}
