package io.github.kemurixd.lurk.android.common.ui

import android.app.ActivityManager
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Rows that are all built in one frame would hold up the opening's movement. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class InTurnTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Robolectric reports no memory at all, which would count as a slow device. */
    @Before
    fun aUsualDevice() =
        shadowOf(activityManager()).setMemoryInfo(ActivityManager.MemoryInfo().apply { totalMem = 4L shl 30 })

    private fun activityManager() = compose.activity.getSystemService(ActivityManager::class.java)

    @Composable
    private fun Rows(count: Int) {
        LurkTheme {
            WithOpening {
                Column { repeat(count) { InTurn(waiting = { Text("waiting") }) { Text("row") } } }
            }
        }
    }

    private fun built() = compose.onAllNodesWithText("row").fetchSemanticsNodes().size

    private fun waiting() = compose.onAllNodesWithText("waiting").fetchSemanticsNodes().size

    @Test
    fun underTheLogoRowsAreBuiltOneByOneWithAFrameBetweenThem() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Rows(ROWS) }

        var before = built()
        var last = before
        assertTrue("$before at first", before <= 1)
        repeat(3 * ROWS) {
            compose.mainClock.advanceTimeByFrame()
            val now = built()
            assertTrue("$last, $before, then $now", now - last <= 1)
            assertEquals(ROWS, now + waiting())
            last = before
            before = now
        }
        assertEquals(ROWS, before)
    }

    @Test
    fun whateverStillWaitsIsBuiltWhenThePupilOpens() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Rows(MANY) }
        compose.mainClock.advanceTimeBy(900)
        assertTrue(waiting() > 0)

        compose.mainClock.advanceTimeBy(120)

        assertEquals(MANY, built())
    }

    @Test
    fun aStillLogoKeepsNothingWaiting() {
        shadowOf(activityManager()).setIsLowRamDevice(true)
        compose.mainClock.autoAdvance = false
        compose.setContent { Rows(ROWS) }

        assertEquals(ROWS, built())
    }

    @Test
    fun afterTheOpeningNothingWaits() {
        val screen = StateRestorationTester(compose)
        screen.setContent { Rows(ROWS) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        screen.emulateSavedInstanceStateRestore()

        assertEquals(ROWS, built())
    }

    private companion object {
        const val ROWS = 8

        /** More than there are frames before the pupil opens. */
        const val MANY = 90
    }
}
