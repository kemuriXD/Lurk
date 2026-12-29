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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.phone.PhoneApp
import io.github.kemurixd.lurk.android.phone.channel
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.player.EngineState
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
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
        assertEquals(915, surface()!!.width)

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
}
