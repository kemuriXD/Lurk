package io.github.kemurixd.lurk.android.tv.watch

import android.app.Application
import android.os.Looper
import android.os.PowerManager
import android.view.KeyEvent
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.ui.FlightTags
import io.github.kemurixd.lurk.android.tv.TV
import io.github.kemurixd.lurk.android.tv.TvApp
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.channel
import io.github.kemurixd.lurk.android.tv.tag
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.player.EngineState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

private const val OK = KeyEvent.KEYCODE_DPAD_CENTER
private const val RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT

/** How wide it is, in pixels. */
private const val SCREEN = 1920f

private const val PLAY_PAUSE = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE

/** Opening a stream with the remote, watching it and leaving it, over the real core and a stand-in for the player. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvWatchingTest {
    private val streams = List(20, ::channel).filter { it.channel.platform == Platform.TWITCH }
    private val app = PlayedApp(streams)
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(app).around(compose)

    private val engine get() = app.engine

    private fun show() {
        // Spinners never come to rest.
        compose.mainClock.autoAdvance = false
        compose.setContent { TvApp() }
        settle()
        // The opening.
        compose.mainClock.advanceTimeBy(1_500)
        settle()
    }

    private fun settle() =
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(200)
        }

    private fun frames(count: Int) =
        repeat(count) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }

    /** The picture on its way, or null once it has landed. */
    private fun flying(): Rect? =
        compose
            .onAllNodes(hasTestTag(FlightTags.PREVIEW), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .firstOrNull()
            ?.boundsInRoot

    private fun card(index: Int): Rect =
        compose
            .onNodeWithTag(TvSpot.Card(streams[index].key).tag, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot

    private fun hasCards() =
        compose
            .onAllNodes(hasTestTag(TvSpot.Card(streams[1].key).tag), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()

    private fun send(vararg codes: Int) =
        compose.runOnUiThread {
            codes.forEach {
                compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, it))
                compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, it))
            }
        }

    private fun press(vararg codes: Int) =
        codes.forEach {
            send(it)
            settle()
        }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun play() {
        engine.emit(EngineState.Playing)
        settle()
    }

    /** Opens the second card. */
    private fun watch() {
        press(RIGHT, OK)
        play()
    }

    private fun hideControls() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
        settle()
    }

    private fun assertFocused(tag: String) =
        assertEquals(
            tag,
            compose
                .onNode(isFocused(), useUnmergedTree = true)
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.TestTag),
        )

    private fun assertOnCard(index: Int) = assertFocused(TvSpot.Card(streams[index].key).tag)

    private fun cardNode(index: Int) = compose.onNodeWithTag(TvSpot.Card(streams[index].key).tag)

    private fun surface(): SurfaceView? =
        compose.activity.window.decorView
            .find()

    private fun View.find(): SurfaceView? =
        when (this) {
            is SurfaceView -> this
            is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).find() }
            else -> null
        }

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun aCardOpensItsStreamAndBackLandsOnTheCard() {
        show()
        assertNull(surface())
        watch()
        assertEquals(streams[1].channel, engine.current.channel)
        assertTrue(
            engine.prepared
                .single()
                .start.play,
        )
        assertNotNull(surface())
        assertFocused(WatchSpot.PlayPause.tag)
        val stops = engine.stopCalls

        back()
        assertEquals("only the controls went", stops, engine.stopCalls)
        assertFocused(WatchSpot.Picture.tag)
        back()

        assertEquals(stops + 1, engine.stopCalls)
        assertNull(surface())
        assertOnCard(1)
        press(RIGHT)
        assertOnCard(2)
    }

    @Test
    fun backWhileItStartsLeavesAndNothingPlays() {
        show()
        press(OK)
        back()
        assertOnCard(0)
        assertEquals(EngineState.Idle, engine.state.value)
    }

    @Test
    fun aSecondStreamOpensLikeTheFirst() {
        show()
        watch()
        back()
        back()
        watch()
        assertEquals(listOf(streams[1].channel, streams[2].channel), engine.prepared.map { it.stream.channel })
        assertFocused(WatchSpot.PlayPause.tag)
    }

    @Test
    fun theControlsHideAfterFiveSecondsAndTheRemotePausesWithoutThem() {
        show()
        watch()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        settle()
        assertFocused(WatchSpot.PlayPause.tag)
        hideControls()
        assertFocused(WatchSpot.Picture.tag)

        press(PLAY_PAUSE)

        assertEquals(1, engine.pauseCalls)
        compose.onNodeWithText("Play").assertExists()
    }

    @Test
    fun theFirstPressAfterTheyHidPressesNothing() {
        show()
        watch()
        hideControls()
        press(OK)
        assertEquals(0, engine.pauseCalls)
        assertFocused(WatchSpot.PlayPause.tag)
        press(OK)
        assertEquals(1, engine.pauseCalls)
    }

    @Test
    fun aQuickPauseAndPlayEndsPlaying() {
        show()
        watch()
        listOf(OK, PLAY_PAUSE).forEach { key ->
            val plays = engine.playCalls
            send(key, key)
            settle()
            assertEquals(plays + 1, engine.playCalls)
            compose.onNodeWithText("Pause").assertExists()

            // The player's word of the pause crosses the second press.
            press(key)
            engine.emit(EngineState.Paused)
            send(key)
            play()
            compose.onNodeWithText("Pause").assertExists()
        }
    }

    @Test
    fun anotherChannelCanBeSwitchedToAndBackStillLandsOnTheCard() {
        show()
        watch()
        press(RIGHT, RIGHT, OK, OK)
        play()
        val other = engine.current.channel
        assertEquals(streams.first { it.key != streams[1].key }.channel, other)

        back()
        back()

        assertOnCard(1)
    }

    @Test
    fun aStreamThatWasStoppedFromOutsideGivesTheListsBack() {
        show()
        watch()
        engine.requestStop()
        settle()
        assertNull(surface())
        assertOnCard(1)
    }

    @Test
    fun leavingTheAppPausesAndComingBackPlaysOn() {
        show()
        watch()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        settle()
        assertEquals(1, engine.pauseCalls)

        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
        assertEquals(1, engine.playCalls)
        assertEquals(1, engine.prepared.size)
    }

    @Test
    fun aStreamIsPausedAfterTheDeviceSlept() {
        show()
        watch()
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app.getSystemService(PowerManager::class.java)).turnScreenOn(false)

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        settle()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()

        assertEquals(1, engine.pauseCalls)
        assertEquals(0, engine.playCalls)
    }

    @Test
    fun aPausedStreamStaysPausedAfterLeavingTheApp() {
        show()
        watch()
        press(PLAY_PAUSE)
        engine.emit(EngineState.Paused)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        settle()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
        assertEquals(0, engine.playCalls)
    }

    @Test
    fun afterHalfAnHourAwayTheListsAreBackAndNothingPlays() {
        show()
        watch()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        settle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(31))
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()

        assertOnCard(0)
        assertEquals(0, engine.playCalls)
        assertEquals(EngineState.Idle, engine.state.value)
    }

    @Test
    fun opensFromTheCardThatWasPressed() {
        show()
        press(RIGHT)
        val card = card(1)
        send(OK)
        frames(2)
        val start = flying()!!
        assertEquals(card.center.x, start.center.x, 3f)
        assertTrue("$start is not the picture of $card", start.top in card.top - 20f..card.top + 5f)
        assertTrue("$start is not the picture of $card", start.width in card.width..card.width * 1.15f)
        frames(10)
        val halfway = flying()!!
        assertTrue("$halfway", halfway.width > start.width * 1.2f && halfway.width < SCREEN)
        settle()
        assertNull(flying())
        assertEquals(1, engine.prepared.size)
    }

    @Test
    fun backHalfwayTurnsRoundFromThere() {
        show()
        press(RIGHT)
        send(OK)
        frames(11)
        val before = flying()!!
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        frames(3)
        val after = flying()!!
        assertEquals("it goes on from where it was", before.width, after.width, 240f)
        assertTrue(after.width < SCREEN)
        settle()
        assertNull(flying())
        assertNull(surface())
        assertOnCard(1)
        assertEquals(EngineState.Idle, engine.state.value)
        assertEquals(0, engine.playCalls)
        assertTrue("no second player", engine.prepared.size <= 1)
    }

    @Test
    fun hiddenChatStaysHiddenForTheNextStreamAndConnectsNoMore() {
        show()
        watch()
        play()
        compose.onNodeWithTag(TvWatchTags.CHAT).assertExists()
        assertEquals(1, app.chat.subscriptionCount.value)

        press(RIGHT, OK)
        compose.onNodeWithTag(TvWatchTags.CHAT).assertDoesNotExist()
        assertEquals(0, app.chat.subscriptionCount.value)

        press(RIGHT, OK, OK)
        play()
        compose.onNodeWithTag(TvWatchTags.CHAT).assertDoesNotExist()
    }

    /** After another channel was switched to, the card of the first isn't its own. */
    @Test
    fun aCardThatHasGoneMeansAFade() {
        show()
        watch()
        press(RIGHT, RIGHT, OK, OK)
        play()
        back()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        frames(2)
        assertNotNull(flying())
        repeat(4) {
            frames(1)
            flying()?.let { assertEquals(SCREEN, it.width, 1f) }
        }
        settle()
        assertNull(flying())
        assertOnCard(1)
    }

    @Test
    fun aSecondPressDuringTheFlightDoesNothing() {
        show()
        press(RIGHT)
        send(OK)
        frames(4)
        send(OK)
        send(RIGHT, OK)
        settle()
        assertEquals(listOf(streams[1].channel), engine.prepared.map { it.stream.channel })
        assertEquals(0, engine.pauseCalls)
    }

    @Test
    fun noListIsDrawnOnceItHasLanded() {
        show()
        press(RIGHT)
        send(OK)
        frames(4)
        assertTrue(hasCards())
        settle()
        assertFalse(hasCards())
    }

    @Test
    fun thePictureStaysUntilTheFirstFrame() {
        show()
        watch()
        // The stand-in for the player never draws one.
        compose.onNodeWithTag(TvWatchTags.PREVIEW, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun onTheWayBackThePictureMovesBeforeTheListIsThere() {
        show()
        watch()
        back()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        frames(2)
        assertTrue("${flying()}", flying()!!.width < SCREEN - 5f)
        assertFalse(hasCards())
        settle()
        assertOnCard(1)
    }

    /** The rest of the list only follows once the picture has landed. */
    @Test
    fun aStepOnTheWayBackShowsItsCardAtOnce() {
        show()
        watch()
        back()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        frames(12)
        cardNode(1).assertIsFocused()
        cardNode(2).assertDoesNotExist()
        send(RIGHT)
        frames(2)
        assertNotNull(flying())
        cardNode(2).assertIsFocused()
        settle()
        assertOnCard(2)
    }

    @Test
    fun anotherPressRightAfterBackOpensThatStream() {
        show()
        watch()
        back()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        // The keys belong to the lists from the first frame on.
        frames(1)
        send(RIGHT, OK)
        settle()
        play()
        assertEquals(listOf(streams[1].channel, streams[2].channel), engine.prepared.map { it.stream.channel })
        assertEquals(streams[2].channel, engine.current.channel)
        assertEquals(EngineState.Playing, engine.state.value)
    }
}
