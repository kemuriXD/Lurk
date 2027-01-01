package io.github.kemurixd.lurk.android.tv

import android.app.Application
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.height
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.browse.LivePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Where the first row stands, and how far a message moves it. */
private const val ROW = 92f
private const val ROOM = 52f

/** The small message on Browse, about a service that doesn't answer. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class MessagePillTest {
    @get:Rule
    val compose = createComposeRule()

    private val tv = TvScreen(compose)
    private val oneDown = live(page = LivePage.Channels(Platform.KICK))

    private fun message() = compose.onNodeWithTag("message").getUnclippedBoundsInRoot()

    @Test
    fun itStandsUnderTheHeaderAndTheFirstRowBelowIt() {
        tv.open(oneDown)
        val message = message()
        assertEquals(480f, (message.left.value + message.right.value) / 2, 0.5f)
        assertEquals(78f, message.top.value, 0.5f)
        assertEquals(48f, message.height.value, 0.5f)
        assertEquals(ROW + ROOM, tv.top(0), 0.5f)
    }

    @Test
    fun theChosenRowMovesDownWithTheOthers() {
        tv.open()
        tv.press(Key.DirectionDown, times = 5)
        tv.show(oneDown)
        tv.assertFocused(card(15))
        assertEquals(ROW + ROOM, tv.top(15), 0.5f)
        assertEquals(ROW + ROOM + 213f, tv.top(18), 0.5f)

        tv.show(live())
        assertEquals(ROW, tv.top(15), 0.5f)
        compose.onNodeWithTag("message").assertDoesNotExist()
    }

    @Test
    fun theListMakesRoomInTwoHundredMilliseconds() {
        tv.open()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { tv.model.show(oneDown) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        assertTrue("${tv.top(0)}", tv.top(0) > ROW + 1 && tv.top(0) < ROW + ROOM - 1)
        compose.mainClock.advanceTimeBy(150)
        assertEquals(ROW + ROOM, tv.top(0), 0.5f)

        compose.runOnUiThread { tv.model.show(live()) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        assertEquals(ROW, tv.top(0), 0.5f)
    }

    @Test
    fun aScreenReaderSaysItWhenItComes() {
        tv.open(oneDown)
        compose
            .onNodeWithText("Kick isn't responding")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}

/** The same with less motion: the message fades, and nothing moves. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class StillMessagePillTest {
    private object StillMotion : MotionDurationScale {
        override val scaleFactor = 0f
    }

    @get:Rule
    val compose = createComposeRule(StillMotion)

    @Test
    fun theListIsInItsNewPlaceAtOnce() {
        val tv = TvScreen(compose)
        tv.open()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { tv.model.show(live(page = LivePage.Channels(Platform.KICK))) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(50)
        assertEquals(ROW + ROOM, tv.top(0), 0.5f)
        assertEquals(
            78f,
            compose
                .onNodeWithTag("message")
                .getUnclippedBoundsInRoot()
                .top.value,
            0.5f,
        )
    }
}
