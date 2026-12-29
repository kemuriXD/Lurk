package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.feature.player.WatchIntent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PresenceTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val sent = mutableListOf<WatchIntent>()

    private fun show() {
        compose.setContent { Presence { sent += it } }
        compose.waitForIdle()
        sent.clear()
    }

    private fun move(state: Lifecycle.State) {
        compose.activityRule.scenario.moveToState(state)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun turnScreenOff() {
        shadowOf(app.getSystemService(PowerManager::class.java)).turnScreenOn(false)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun listeners() =
        shadowOf(app).registeredReceivers.count { it.intentFilter.hasAction(Intent.ACTION_SCREEN_OFF) }

    @Test
    fun leavingWithTheScreenOnIsOnlyLeaving() {
        show()

        move(Lifecycle.State.CREATED)

        assertEquals(listOf<WatchIntent>(WatchIntent.AppLeft), sent)
    }

    @Test
    fun aStopAsTheDeviceSleepsSaysSo() {
        show()
        turnScreenOff()

        move(Lifecycle.State.CREATED)

        assertEquals(listOf<WatchIntent>(WatchIntent.DeviceSleeps), sent)
        assertEquals(0, listeners())
    }

    @Test
    fun aSleepAfterLeavingCountsToo() {
        show()
        move(Lifecycle.State.CREATED)

        turnScreenOff()

        assertEquals(listOf(WatchIntent.AppLeft, WatchIntent.DeviceSleeps), sent)
    }

    @Test
    fun aScreenReportedOffWhileTheAppIsOnItSaysNothing() {
        show()

        turnScreenOff()

        assertEquals(emptyList<WatchIntent>(), sent)
        assertEquals(0, listeners())
    }

    @Test
    fun afterTheReturnNothingListensAnyMore() {
        show()
        move(Lifecycle.State.CREATED)
        assertEquals(1, listeners())

        move(Lifecycle.State.RESUMED)
        assertEquals(0, listeners())
        turnScreenOff()

        assertEquals(listOf(WatchIntent.AppLeft, WatchIntent.AppReturned), sent)
    }

    @Test
    fun anAppThatIsClosedWhileAwayLeavesNothingBehind() {
        show()
        move(Lifecycle.State.CREATED)

        move(Lifecycle.State.DESTROYED)

        assertEquals(0, listeners())
    }

    @Test
    fun turningTheDeviceIsNotLeaving() {
        show()

        compose.activityRule.scenario.recreate()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(emptyList<WatchIntent>(), sent)
        assertEquals(0, listeners())
    }
}
