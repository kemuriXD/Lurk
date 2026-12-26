package io.github.kemurixd.lurk.feature.player

import androidx.lifecycle.ViewModelStore
import io.github.kemurixd.lurk.core.model.Stream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** The app going away and coming back, in every order: no sound without the app, and none that nobody asked for. */
@OptIn(ExperimentalCoroutinesApi::class)
class WatchLeavingTest {
    private val store = ViewModelStore()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.screen() = WatchRig(this, store)

    @Test
    fun aStreamTheSystemPausedStaysPausedOnReturn() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.player.emit(EngineState.Paused)

            screen.send(WatchIntent.AppLeft, WatchIntent.AppReturned)

            assertEquals(WatchView.PAUSED, screen.ui.view)
            assertEquals(0, screen.player.engine.playCalls)
        }

    @Test
    fun leavingTwiceStillPlaysOnReturn() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.send(WatchIntent.AppLeft)
            screen.player.emit(EngineState.Paused)
            screen.send(WatchIntent.AppLeft)

            screen.send(WatchIntent.AppReturned)
            assertEquals(1, screen.player.engine.playCalls)

            screen.send(WatchIntent.AppReturned)
            assertEquals(1, screen.player.engine.playCalls)
        }

    @Test
    fun leavingAgainDuringTheReturnStaysPaused() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.send(WatchIntent.AppLeft)
            screen.player.emit(EngineState.Paused)

            screen.send(WatchIntent.AppReturned, WatchIntent.AppLeft)
            assertTrue(screen.player.state.paused)

            screen.send(WatchIntent.AppReturned)
            assertFalse(screen.player.state.paused)
        }

    @Test
    fun aReturnWithoutLeavingChangesNothing() =
        runTest {
            val screen = screen()
            screen.send(WatchIntent.AppReturned)
            screen.watch()
            screen.pause()

            screen.send(WatchIntent.AppReturned)

            assertEquals(WatchView.PAUSED, screen.ui.view)
            assertEquals(0, screen.player.engine.seekToLiveCalls)
        }

    @Test
    fun leavingWhileStartingStartsItPaused() =
        runTest {
            val screen = screen()
            val grant = CompletableDeferred<Unit>()
            screen.player.source.onGrant = { grant.await() }
            screen.open()
            screen.send(WatchIntent.AppLeft)
            grant.complete(Unit)
            runCurrent()

            screen.assertPausedUntilTheReturn(STREAM)
        }

    @Test
    fun leavingInTheMomentOfOpeningStartsItPaused() =
        runTest {
            val screen = screen()
            screen.send(WatchIntent.Open(STREAM), WatchIntent.AppLeft)

            screen.assertPausedUntilTheReturn(STREAM)
        }

    @Test
    fun leavingInTheMiddleOfASwitchStartsItPaused() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.send(WatchIntent.SwitchTo(OTHER), WatchIntent.AppLeft)

            screen.assertPausedUntilTheReturn(OTHER)
        }

    @Test
    fun aSwitchThatArrivesAfterLeavingStartsPaused() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.send(WatchIntent.AppLeft, WatchIntent.SwitchTo(OTHER))

            screen.assertPausedUntilTheReturn(OTHER)
        }

    private fun WatchRig.assertPausedUntilTheReturn(stream: Stream) {
        assertEquals(stream, ui.stream)
        assertEquals(WatchView.PAUSED, ui.view)
        assertFalse(start.play)
        assertEquals(0, player.engine.playCalls)

        player.emit(EngineState.Paused)
        send(WatchIntent.AppReturned)
        assertEquals(stream, ui.stream)
        assertEquals(1, player.engine.playCalls)
    }

    @Test
    fun nothingPlaysWhileTheAppIsAway() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.send(WatchIntent.AppLeft)
            screen.player.emit(EngineState.Paused)

            screen.send(WatchIntent.PlayPause, WatchIntent.BackToLive, WatchIntent.Reload, WatchIntent.TryAgain)
            screen.player.emit(EngineState.Failed(EngineError.Network))
            screen.player.wait(1.minutes)

            assertEquals(0, screen.player.engine.playCalls)
            assertEquals(2, screen.player.engine.prepared.size, "only the reconnect")
            assertFalse(screen.start.play)
        }

    @Test
    fun aReturnDoesNotStartAStreamThatIsOver() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.fail()
            screen.send(WatchIntent.AppLeft, WatchIntent.AppReturned)
            assertEquals(WatchView.WONT_PLAY, screen.ui.view)

            // It ends while the app is away.
            screen.watch()
            screen.send(WatchIntent.AppLeft)
            screen.player.emit(EngineState.Ended)
            screen.send(WatchIntent.AppReturned)
            assertEquals(WatchView.ENDED, screen.ui.view)
            assertEquals(2, screen.player.source.calls)
        }

    @Test
    fun closingStopsTheStream() =
        runTest {
            val screen = screen()
            screen.watch()
            screen.send(WatchIntent.ShowSwitch(true))

            screen.send(WatchIntent.Close)

            assertEquals(WatchUiState(), screen.ui)
            assertEquals(EngineState.Idle, screen.player.engine.state.value)

            screen.send(WatchIntent.AppLeft, WatchIntent.AppReturned)
            assertEquals(0, screen.player.engine.playCalls)
        }

    @Test
    fun clearingStopsTheStreamAndEndsItsCollectors() =
        runTest {
            val screen = screen()
            screen.watch()
            var ended: Throwable? = null
            backgroundScope.launch {
                try {
                    screen.model.state.collect {}
                } catch (e: CancellationException) {
                    ended = e
                }
            }
            runCurrent()

            store.clear()
            runCurrent()

            assertEquals(EngineState.Idle, screen.player.engine.state.value)
            assertNull(screen.player.state.stream)
            assertTrue(ended is CancellationException)
        }

    private companion object {
        val STREAM = PlayerRig.STREAM
        val OTHER = PlayerRig.OTHER
    }
}
