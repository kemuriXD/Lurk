package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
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

private const val SECOND = 1_000L

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class DotClockTest {
    @get:Rule
    val compose = createComposeRule()

    private var wakes = 0
    private var composed = 0
    private var redrawn = 0
    private var dots by mutableIntStateOf(0)

    private val screen =
        object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }

    private fun show(count: Int) {
        dots = count
        screen.lifecycle.currentState = Lifecycle.State.RESUMED
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides screen) { Page() }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    @Composable
    private fun Page() {
        LurkTheme {
            OneDotClock(woken = { wakes++ }) {
                Column {
                    Box(Modifier.size(10.dp))
                    repeat(dots) {
                        LiveDot(live = true, moving = true, DotProbe({ composed++ }, { redrawn++ }))
                    }
                }
            }
        }
    }

    private fun wakesInASecond(): Int {
        wakes = 0
        redrawn = 0
        compose.mainClock.advanceTimeBy(SECOND)
        compose.waitForIdle()
        return wakes
    }

    @Test
    fun twelveDotsWakeTheAppTenTimesASecond() {
        show(12)

        val woken = wakesInASecond()

        assertTrue("$woken wakes", woken in 8..10)
        assertEquals("each dot at each step", 12 * woken, redrawn)
        assertEquals(12, composed)
    }

    @Test
    fun noDotNoClock() {
        show(0)
        assertEquals(0, wakesInASecond())

        compose.runOnUiThread { dots = 1 }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        assertTrue(wakesInASecond() in 8..10)

        compose.runOnUiThread { dots = 0 }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        assertEquals(0, wakesInASecond())
    }

    @Test
    fun whileTheAppCannotBeSeenTheClockStops() {
        show(3)
        compose.runOnUiThread { screen.lifecycle.currentState = Lifecycle.State.CREATED }
        compose.mainClock.advanceTimeBy(100)
        assertEquals(0, wakesInASecond())

        compose.runOnUiThread { screen.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.mainClock.advanceTimeBy(100)
        assertTrue(wakesInASecond() in 8..10)
    }

    @Test
    fun stillWithLessMotion() {
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)

        show(12)

        assertEquals(0, wakesInASecond())
        assertEquals(0, redrawn)
    }
}
