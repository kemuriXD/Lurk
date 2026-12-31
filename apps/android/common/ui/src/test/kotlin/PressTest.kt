package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val WIDTH = 100f

/** A frame until the press is known, and one until the movement starts. */
private const val STARTS = 32L

private class Pressed(
    private val compose: ComposeContentTestRule,
) {
    private val source = MutableInteractionSource()
    val down = PressInteraction.Press(Offset.Zero)

    fun show() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.pressed(source, Press.BUTTON)) { Box(Modifier.testTag("button").size(WIDTH.dp)) }
        }
        compose.mainClock.advanceTimeBy(100)
    }

    fun send(interaction: Interaction) = compose.runOnUiThread { assertTrue(source.tryEmit(interaction)) }

    fun size(): Float =
        compose
            .onNodeWithTag("button")
            .fetchSemanticsNode()
            .boundsInRoot.width / WIDTH
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h400dp-mdpi")
class PressTest {
    @get:Rule
    val compose = createComposeRule()

    private val button = Pressed(compose)

    @Test
    fun aPressIsThereAfter80MillisecondsAndGoneAfter200() {
        button.show()
        button.send(button.down)
        compose.mainClock.advanceTimeBy(48)
        assertTrue("${button.size()}", button.size() in 0.945f..0.995f)
        compose.mainClock.advanceTimeBy(STARTS + 32)
        assertEquals(Press.BUTTON, button.size(), 0.001f)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("while it is held", Press.BUTTON, button.size(), 0.001f)

        button.send(PressInteraction.Release(button.down))
        compose.mainClock.advanceTimeBy(100)
        assertTrue("${button.size()}", button.size() in 0.945f..0.999f)
        compose.mainClock.advanceTimeBy(100 + STARTS)
        assertEquals(1f, button.size(), 0.001f)
    }

    @Test
    fun aVeryShortPressIsSeenToo() {
        button.show()
        button.send(button.down)
        button.send(PressInteraction.Release(button.down))
        compose.mainClock.advanceTimeBy(80 + STARTS)
        assertEquals(Press.BUTTON, button.size(), 0.015f)
        compose.mainClock.advanceTimeBy(200 + STARTS)
        assertEquals(1f, button.size(), 0.001f)
    }

    @Test
    fun aSecondPressInBetweenActsAtOnce() {
        button.show()
        button.send(button.down)
        compose.mainClock.advanceTimeBy(80 + STARTS)
        button.send(PressInteraction.Release(button.down))
        compose.mainClock.advanceTimeBy(112)
        val onItsWay = button.size()

        button.send(PressInteraction.Press(Offset.Zero))
        compose.mainClock.advanceTimeBy(STARTS + 16)
        assertTrue("$onItsWay, then ${button.size()}", button.size() < onItsWay)
        compose.mainClock.advanceTimeBy(80)
        assertEquals(Press.BUTTON, button.size(), 0.001f)
    }

    @Test
    fun aPressThatBecomesAScrollGoesBack() {
        button.show()
        button.send(button.down)
        compose.mainClock.advanceTimeBy(48)
        button.send(PressInteraction.Cancel(button.down))
        compose.mainClock.advanceTimeBy(200 + STARTS)
        assertEquals(1f, button.size(), 0.001f)
    }

    /** A remote has no finger on the glass, so there what is held down is known from the keys. */
    @Test
    fun aKeyThatIsHeldDownDoesTheSame() {
        var isDown by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.pressed("key", Press.CARD) { isDown }) { Box(Modifier.testTag("button").size(WIDTH.dp)) }
        }
        compose.mainClock.advanceTimeBy(100)
        assertEquals(1f, button.size(), 0.001f)
        compose.runOnUiThread { isDown = true }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80 + 2 * STARTS)
        assertEquals(Press.CARD, button.size(), 0.001f)
        compose.runOnUiThread { isDown = false }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200 + 2 * STARTS)
        assertEquals(1f, button.size(), 0.001f)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h400dp-mdpi")
class PressStillTest {
    @get:Rule
    val compose = createComposeRule(StillMotion)

    @Test
    fun withLessMotionTheSizeStays() {
        val button = Pressed(compose)
        button.show()
        button.send(button.down)
        repeat(12) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals(1f, button.size(), 0f)
        }
    }
}
