package io.github.kemurixd.lurk.android.phone.watch

import android.app.Application
import android.content.pm.ActivityInfo
import android.os.Looper
import android.os.PowerManager
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.ui.FlightTags
import io.github.kemurixd.lurk.android.phone.PhoneApp
import io.github.kemurixd.lurk.android.phone.channel
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.player.EngineState
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

private const val FRAME = 16L
private val UPRIGHT = DpSize(412.dp, 915.dp)
private val SIDEWAYS = DpSize(915.dp, 412.dp)

/** Opening a stream from the list, watching it and leaving it, over the real core and a stand-in for the player. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w920dp-h920dp-mdpi")
class WatchingTest {
    private val streams = List(20, ::channel).filter { it.channel.platform == Platform.TWITCH }
    private val app = PlayedApp(streams)
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(app).around(compose)

    private val engine get() = app.engine
    private var size by mutableStateOf(UPRIGHT)

    private fun show() {
        // Spinners never come to rest.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(contentAlignment = Alignment.TopStart) { Box(Modifier.requiredSize(size)) { PhoneApp() } }
        }
        settle()
        // The opening.
        compose.mainClock.advanceTimeBy(1_000)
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

    private fun hasList() =
        compose.onAllNodes(hasScrollToNodeAction(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun open(index: Int = 0) {
        compose.onNode(row(index)).performClick()
        settle()
    }

    private fun watch(index: Int = 0) {
        open(index)
        engine.emit(EngineState.Playing)
        settle()
    }

    private fun row(index: Int) = hasContentDescription("${streams[index].displayName},", substring = true)

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun assertOnTheList() = compose.onNode(hasScrollToNodeAction()).assertIsDisplayed()

    private fun surface(): SurfaceView? =
        compose.activity.window.decorView
            .find()

    private fun View.find(): SurfaceView? =
        when (this) {
            is SurfaceView -> this
            is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).find() }
            else -> null
        }

    /** How long the picture is on its way after [press], by the test clock. */
    private fun flightAfter(press: () -> Unit): Long {
        press()
        var count = 0
        repeat(40) {
            frames(1)
            if (flying() != null) count++
        }
        return count * FRAME
    }

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun theWayToThePlayerAndBackTakesAQuarterOfASecond() {
        show()

        val there = flightAfter { compose.onNode(row(0)).performClick() }
        engine.emit(EngineState.Playing)
        settle()
        val back = flightAfter { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() } }

        // With the few frames it takes to set off.
        assertTrue("$there", there in 240L..240L + 4 * FRAME)
        assertTrue("$back", back in 240L..240L + 4 * FRAME)
    }

    @Test
    fun chatStaysConnectedAsThePhoneIsTurnedAndNoLongerThanTheStreamIsOpen() {
        show()
        assertEquals(0, app.chat.subscriptionCount.value)
        watch()
        assertEquals(1, app.chat.subscriptionCount.value)
        compose.onNodeWithText("Sign in to chat").assertExists()

        compose.runOnUiThread { size = SIDEWAYS }
        settle()
        compose.onNodeWithContentDescription("Chat over the video").assertExists()
        assertEquals(1, app.chat.subscriptionCount.value)

        compose.runOnUiThread { size = UPRIGHT }
        settle()
        back()
        assertEquals(0, app.chat.subscriptionCount.value)
    }

    @Test
    fun aChannelInTheListOpensAndPlays() {
        show()
        assertNull(surface())

        watch()

        assertEquals(1, engine.prepared.size)
        assertTrue(
            engine.prepared
                .single()
                .start.play,
        )
        compose.onNodeWithContentDescription("Pause").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).assertDoesNotExist()
        assertNotNull(surface())
    }

    @Test
    fun turningKeepsTheSurfaceAndPreparesOnce() {
        show()
        watch()
        val before = surface()

        size = SIDEWAYS
        settle()
        compose.onNodeWithContentDescription("Exit full screen").assertIsDisplayed()
        assertSame(before, surface())
        assertEquals("beside chat", 559, surface()!!.width)

        size = UPRIGHT
        settle()
        compose.onNodeWithContentDescription("Full screen").assertIsDisplayed()
        assertSame(before, surface())
        assertEquals(412, surface()!!.width)
        assertEquals(1, engine.prepared.size)
        assertEquals(0, engine.pauseCalls)
    }

    @Test
    fun backStopsTheStreamAndTheListIsWhereItWas() {
        show()
        // Nothing on the list keeps moving, and the scroll waits for its frames.
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(row(12))
        compose.mainClock.autoAdvance = false
        watch(12)
        val stops = engine.stopCalls

        back()

        assertEquals(stops + 1, engine.stopCalls)
        assertNull(surface())
        assertOnTheList()
        compose.onNode(row(12)).assertIsDisplayed()
    }

    @Test
    fun backBeforeThereIsAnAddressPreparesNothing() {
        val address = CompletableDeferred<Unit>()
        app.twitch.onGrant = { address.await() }
        show()
        open()

        back()
        address.complete(Unit)
        settle()

        assertOnTheList()
        assertEquals(emptyList<Any>(), engine.prepared)
        assertEquals(0, engine.playCalls)
    }

    @Test
    fun backWhileThePlayerIsStillPreparingStopsItLast() {
        val calls = mutableListOf<String>()
        val prepared = CompletableDeferred<Unit>()
        engine.onPrepare = {
            calls += "prepare"
            prepared.await()
        }
        show()
        open()
        val stops = engine.stopCalls

        back()
        prepared.complete(Unit)
        settle()

        assertOnTheList()
        assertEquals(listOf("prepare"), calls)
        assertEquals(stops + 1, engine.stopCalls)
        assertEquals(0, engine.playCalls)
        assertEquals(EngineState.Idle, engine.state.value)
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
    fun aDialogOverTheAppPausesNothing() {
        show()
        watch()

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        settle()

        assertEquals(0, engine.pauseCalls)
    }

    @Test
    fun afterHalfAnHourAwayTheListIsBackAndNothingPlays() {
        show()
        watch()

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        settle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(31))
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()

        assertOnTheList()
        assertEquals(0, engine.playCalls)
        assertEquals(EngineState.Idle, engine.state.value)
    }

    @Test
    fun anotherChannelAfterOneStartsAnew() {
        show()
        watch(0)
        back()

        watch(1)

        assertEquals(
            listOf(streams[0].channel, streams[1].channel),
            engine.prepared.map { it.stream.channel },
        )
        compose.onNodeWithContentDescription("Pause").assertIsDisplayed()
    }

    @Test
    fun onlyTheStreamTurns() {
        show()
        // This screen is as wide as a tablet, which turns as it likes until somebody asks for more.
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)
        watch()

        compose.onNodeWithContentDescription("Full screen").performClick()
        settle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, compose.activity.requestedOrientation)

        back()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)
        compose.onAllNodesWithText("Live channels").assertCountEquals(1)
    }

    @Test
    fun opensFromTheCardThatWasPressed() {
        show()
        val row = compose.onNode(row(2)).fetchSemanticsNode().boundsInRoot
        compose.onNode(row(2)).performClick()
        frames(2)
        val start = flying()!!
        assertTrue("$start is not the picture of $row", start.center.y in row.top..row.bottom)
        assertTrue("$start is not the picture of $row", start.right < row.center.x)
        frames(10)
        val halfway = flying()!!
        assertTrue("$halfway", halfway.width > start.width * 1.2f && halfway.width < size.width.value)
        settle()
        assertNull(flying())
        assertEquals(1, engine.prepared.size)
    }

    @Test
    fun backHalfwayTurnsRoundFromThere() {
        show()
        compose.onNode(row(2)).performClick()
        frames(11)
        val before = flying()!!
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        frames(2)
        assertEquals("it goes on from where it was", before.width, flying()!!.width, 60f)
        settle()
        assertNull(flying())
        assertNull(surface())
        assertOnTheList()
        assertEquals(EngineState.Idle, engine.state.value)
        assertEquals(0, engine.playCalls)
        assertTrue("no second player", engine.prepared.size <= 1)
    }

    /** The list of a phone is upright, so there is no card to go to while the phone lies sideways. */
    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun aCardThatHasGoneMeansAFade() {
        show()
        watch()
        size = SIDEWAYS
        settle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        frames(3)
        val start = flying()!!
        frames(3)
        flying()?.let { assertEquals(start, it) }
        settle()
        assertNull(flying())
        assertOnTheList()
    }

    /** Pulls the list down. The new one, without the channel at [index], is there once the result is completed. */
    private fun refreshWithout(index: Int): CompletableDeferred<Unit> {
        val answer = CompletableDeferred<Unit>()
        app.service.topLive = {
            answer.await()
            Outcome.Success(Page(streams - streams[index], null))
        }
        val before = app.service.topLiveCalls
        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeDown() }
        settle()
        assertEquals("the list was asked for anew", before + 1, app.service.topLiveCalls)
        return answer
    }

    /**
     * It may look for its card for three frames before it fades, which is still shorter than any flight. In the frame
     * in which it lands it is elsewhere, but has faded by then.
     */
    private fun assertFadesAt(place: Rect) {
        val seen =
            generateSequence {
                frames(1)
                flying()
            }.take(30).toList()
        assertTrue("${seen.size} frames", seen.size in 5..15)
        assertEquals(setOf(place), seen.dropLast(1).toSet())
    }

    private fun assertGoneFromTheList(index: Int) {
        assertNull(flying())
        assertOnTheList()
        compose.onNode(row(index)).assertDoesNotExist()
        compose.onNode(row(index + 1)).assertIsDisplayed()
    }

    @Test
    fun aChannelThatLeftTheListUnderTheStreamFadesWhereItIs() {
        show()
        val answer = refreshWithout(2)
        watch(2)
        answer.complete(Unit)
        settle()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        frames(2)
        val start = flying()!!
        assertEquals("as wide as the player", size.width.value, start.width, 1f)
        assertFadesAt(start)
        assertGoneFromTheList(2)
    }

    @Test
    fun aChannelThatLeavesTheListOnTheWayBackFadesFromThere() {
        show()
        val answer = refreshWithout(2)
        watch(2)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        frames(10)
        assertTrue("on its way", flying()!!.width < size.width.value * 0.95f)
        answer.complete(Unit)
        frames(3)
        val there = flying()!!
        assertTrue("$there", there.width > 200f)
        assertFadesAt(there)
        assertGoneFromTheList(2)
    }

    @Test
    fun aSecondPressDuringTheFlightDoesNothing() {
        show()
        val row = compose.onNode(row(2)).fetchSemanticsNode().boundsInRoot
        val press = {
            compose.onRoot().performTouchInput {
                down(row.center)
                up()
            }
        }
        press()
        frames(3)
        press()
        settle()
        assertEquals(listOf(streams[2].channel), engine.prepared.map { it.stream.channel })
    }

    @Test
    fun noListIsDrawnOnceItHasLanded() {
        show()
        compose.onNode(row(0)).performClick()
        frames(3)
        assertTrue(hasList())
        settle()
        assertFalse(hasList())
    }

    @Test
    fun thePictureStaysUntilTheFirstFrame() {
        show()
        watch()
        // The stand-in for the player never draws one.
        compose.onNodeWithTag(WatchTags.PREVIEW, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun turnedSidewaysItStillLands() {
        show()
        compose.onNode(row(0)).performClick()
        frames(8)
        size = SIDEWAYS
        settle()
        engine.emit(EngineState.Playing)
        settle()
        assertNull(flying())
        compose.onNodeWithContentDescription("Exit full screen").assertIsDisplayed()
        assertEquals("beside chat", 559, surface()!!.width)
        assertEquals(1, engine.prepared.size)
    }
}
