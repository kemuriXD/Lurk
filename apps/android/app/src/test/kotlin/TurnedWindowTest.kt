package io.github.kemurixd.lurk.android.app

import android.app.Application
import android.content.res.Configuration
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.player.NowPlaying
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.testing.FakePlayerEngine
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.testStream
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app's window with a stream open in it, which nothing but leaving the app may interrupt. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class TurnedWindowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var window: ActivityController<MainActivity>
    private val nowPlaying get() =
        KoinPlatform
            .getKoin()
            .get<NowPlaying>()
            .state.value

    @Before
    fun openAStream() {
        val twitch = FakeStreamingPlatform(Platform.TWITCH)
        twitch.topLive = { Outcome.Success(Page(listOf(testStream(Platform.TWITCH, displayName = "Mossback")), null)) }
        loadKoinModules(
            module {
                single<List<StreamingPlatform>> { listOf(twitch) }
                single<PlayerEngine> { FakePlayerEngine() }
                // Nothing is ever answered, so the stream stays on its way.
                single { HttpClient(MockEngine { awaitCancellation() }) }
            },
        )
        compose.mainClock.autoAdvance = false
        window = Robolectric.buildActivity(MainActivity::class.java).setup()
        settle(times = 8)
        compose.onNode(hasContentDescription("Mossback,", substring = true)).performClick()
        settle()
        assertNotNull(nowPlaying.stream)
    }

    @After
    fun tearDown() {
        window.close()
        stopKoin()
    }

    private fun settle(times: Int = 4) =
        repeat(times) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(200)
            // The app asks for its lists off the main thread.
            Thread.sleep(20)
        }

    private fun change(change: Configuration.() -> Unit) {
        val now = ApplicationProvider.getApplicationContext<Application>().resources.configuration
        window.configurationChange(Configuration(now).apply(change))
        settle()
    }

    private fun turn() =
        change {
            orientation = Configuration.ORIENTATION_LANDSCAPE
            screenWidthDp = 915
            screenHeightDp = 412
        }

    @Test
    fun aTurnedPhoneKeepsItsWindow() {
        val before = window.get()

        turn()

        assertSame(before, window.get())
        assertFalse(before.isDestroyed)
        assertFalse(nowPlaying.paused)
    }

    @Test
    fun aWindowMadeAnewGoesOnWithTheSameStream() {
        val stream = nowPlaying.stream

        window.recreate()
        settle()

        assertEquals(stream, nowPlaying.stream)
        assertFalse(nowPlaying.paused)
        compose.onNodeWithContentDescription("Close stream").assertIsDisplayed()
    }

    @Test
    fun leavingTheAppPausesIt() {
        window.pause().stop()
        settle()

        assertTrue(nowPlaying.paused)
    }
}
