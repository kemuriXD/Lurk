package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.coroutines.EmptyCoroutineContext

/** A fade is no movement, so it takes its time with less motion as well. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h400dp-mdpi")
class FadingTest(
    lessMotion: Boolean,
) {
    @get:Rule
    val compose = createComposeRule(if (lessMotion) StillMotion else EmptyCoroutineContext)

    private var visible by mutableStateOf(false)

    private fun show(first: Boolean) {
        visible = first
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.testTag("ground").size(20.dp).background(Color.Black)) {
                Fading(visible, inMillis = 150, outMillis = 250) {
                    Box(Modifier.testTag("content").size(20.dp).background(Color.White))
                }
            }
        }
        compose.mainClock.advanceTimeByFrame()
    }

    /** From 0, when nothing is seen of it, to 1. */
    private fun strength(): Float {
        val picture = compose.onNodeWithTag("ground").captureToImage().asAndroidBitmap()
        return android.graphics.Color.red(picture.getPixel(10, 10)) / 255f
    }

    private fun change(to: Boolean) {
        compose.runOnUiThread { visible = to }
        compose.waitForIdle()
    }

    @Test
    fun whatIsThereFromTheStartDoesNotFadeIn() {
        show(first = true)
        assertEquals(1f, strength(), 0f)
    }

    @Test
    fun itComesFastAndGoesSlowly() {
        show(first = false)
        compose.onNodeWithTag("content").assertDoesNotExist()

        change(to = true)
        compose.mainClock.advanceTimeBy(80)
        assertTrue("${strength()}", strength() in 0.1f..0.9f)
        compose.mainClock.advanceTimeBy(70 + 32)
        assertEquals(1f, strength(), 0f)

        change(to = false)
        compose.mainClock.advanceTimeBy(170)
        assertTrue("${strength()}", strength() in 0.05f..0.9f)
        compose.mainClock.advanceTimeBy(80 + 48)
        assertEquals(0f, strength(), 0f)
        compose.onNodeWithTag("content").assertDoesNotExist()
    }

    @Test
    fun halfwayItTurnsRound() {
        show(first = true)
        change(to = false)
        compose.mainClock.advanceTimeBy(128)
        val before = strength()
        change(to = true)
        compose.mainClock.advanceTimeBy(96)
        assertTrue("$before, then ${strength()}", strength() > before)
        compose.mainClock.advanceTimeBy(100)
        assertEquals(1f, strength(), 0f)
    }

    companion object {
        @JvmStatic
        @Parameters(name = "lessMotion={0}")
        fun motions() = listOf(false, true)
    }
}
