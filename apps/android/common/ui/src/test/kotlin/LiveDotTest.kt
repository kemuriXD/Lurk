package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import android.provider.Settings
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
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
@Config(sdk = [35], application = Application::class)
class LiveDotTest {
    @get:Rule
    val compose = createComposeRule()

    private var composed = 0
    private var redrawn = 0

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

    private companion object {
        const val TEN_SECONDS = 10_000L
    }
}
