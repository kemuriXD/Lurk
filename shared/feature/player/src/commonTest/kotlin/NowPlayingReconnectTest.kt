package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** A network or IO failure while a stream is open never ends it: it shows Reconnecting and comes back by itself. */
@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingReconnectTest {
    private fun TestScope.playing(): PlayerRig {
        val rig = PlayerRig(this)
        rig.open()
        rig.engine.emit(EngineState.Playing)
        runCurrent()
        return rig
    }

    @Test
    fun aReloadWithoutANetworkPlaysOnceItReturns() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.network.isOnline.value = false
            rig.source.next = { Outcome.Failure(LurkError.Offline) }
            rig.run { reload() }
            rig.wait(5.minutes)
            assertEquals(Phase.Reconnecting, rig.state.phase)
            assertEquals(2, rig.source.calls, "nothing is asked for without a network")

            rig.source.next = { call -> Outcome.Success(FakePlaybackSource.grantFor(call)) }
            rig.network.isOnline.value = true
            runCurrent()
            rig.emit(EngineState.Playing)

            assertEquals(3, rig.source.calls)
            assertEquals(Phase.Playing, rig.state.phase)
        }

    @Test
    fun aReloadThatIsRefusedStaysAFailureWithOrWithoutANetwork() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.source.next = { Outcome.Failure(LurkError.SchemaChanged) }
            listOf(true, false).forEachIndexed { index, online ->
                rig.network.isOnline.value = online
                rig.run { reload() }
                rig.network.isOnline.value = true
                rig.wait(5.minutes)

                assertEquals(Phase.Failed(LurkError.SchemaChanged), rig.state.phase, "online: $online")
                assertEquals(2 + index, rig.source.calls)
            }
        }

    @Test
    fun aPauseWhileThereIsNoNetworkIsKeptWhenItReturns() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.network.isOnline.value = false
            rig.source.next = { Outcome.Failure(LurkError.Offline) }
            rig.run { reload() }
            rig.run { pause() }

            rig.source.next = { call -> Outcome.Success(FakePlaybackSource.grantFor(call)) }
            rig.network.isOnline.value = true
            runCurrent()

            assertEquals(false, rig.lastStart().play)
        }

    @Test
    fun networkFailureWhileOfflineWaitsForTheNetworkThenResumes() =
        runTest {
            val rig = playing()
            rig.network.isOnline.value = false

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            assertEquals(Phase.Reconnecting, rig.state.phase)

            advanceTimeBy(5.minutes)
            runCurrent()
            assertEquals(1, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)

            rig.network.isOnline.value = true
            runCurrent()
            assertEquals(2, rig.source.calls)
            assertEquals(2, rig.engine.prepared.size)
            assertEquals(Phase.Reconnecting, rig.state.phase)

            rig.engine.emit(EngineState.Playing)
            runCurrent()
            assertEquals(Phase.Playing, rig.state.phase)
        }

    @Test
    fun networkFailureWhileOnlineRetriesWithBackoff() =
        runTest {
            val rig = playing()

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(900.milliseconds)
            assertEquals(1, rig.source.calls)
            advanceTimeBy(200.milliseconds)
            assertEquals(2, rig.source.calls)

            // Still failing: the next try waits twice as long.
            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(1_900.milliseconds)
            assertEquals(2, rig.source.calls)
            advanceTimeBy(200.milliseconds)
            assertEquals(3, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun playingAgainResetsTheBackoff() =
        runTest {
            val rig = playing()
            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(1_100.milliseconds)
            rig.engine.emit(EngineState.Playing)
            runCurrent()

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(1_100.milliseconds)

            assertEquals(3, rig.source.calls)
        }

    @Test
    fun retryableResolveFailureKeepsReconnecting() =
        runTest {
            val rig = playing()
            rig.source.next = { call -> if (call == 1) TIMEOUT else Outcome.Success(FakePlaybackSource.grantFor(call)) }

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(1_100.milliseconds)
            assertEquals(2, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)

            advanceTimeBy(2_100.milliseconds)
            assertEquals(3, rig.source.calls)
            assertEquals(2, rig.engine.prepared.size)
            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun stopCancelsAPendingRetry() =
        runTest {
            val rig = playing()
            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()

            rig.nowPlaying.stop()
            runCurrent()
            advanceTimeBy(1.minutes)

            assertEquals(1, rig.source.calls)
            assertEquals(Phase.Idle, rig.state.phase)
        }

    @Test
    fun malformedSourceStillFails() =
        runTest {
            val rig = playing()

            rig.engine.emit(EngineState.Failed(EngineError.Source))
            runCurrent()
            advanceTimeBy(1.minutes)

            assertEquals(Phase.Failed(LurkError.Unexpected), rig.state.phase)
            assertEquals(1, rig.source.calls)
        }

    @Test
    fun shortRebufferShowsOnlyTheSpinner() =
        runTest {
            val rig = playing()

            rig.engine.emit(EngineState.Buffering)
            runCurrent()
            assertEquals(Phase.Buffering, rig.state.phase)
            advanceTimeBy(2_900.milliseconds)
            assertEquals(Phase.Buffering, rig.state.phase)

            rig.engine.emit(EngineState.Playing)
            runCurrent()
            advanceTimeBy(1.minutes)
            assertEquals(Phase.Playing, rig.state.phase)
        }

    @Test
    fun rebufferLongerThanThreeSecondsShowsReconnecting() =
        runTest {
            val rig = playing()

            rig.engine.emit(EngineState.Buffering)
            runCurrent()
            advanceTimeBy(3_100.milliseconds)

            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun rebufferWhileOfflineShowsReconnectingAtOnce() =
        runTest {
            val rig = playing()
            rig.network.isOnline.value = false

            rig.engine.emit(EngineState.Buffering)
            runCurrent()

            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun networkDropDuringARebufferShowsReconnecting() =
        runTest {
            val rig = playing()
            rig.engine.emit(EngineState.Buffering)
            runCurrent()

            rig.network.isOnline.value = false
            runCurrent()

            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun reloadShowsTheSpinnerNotReconnecting() =
        runTest {
            val rig = playing()
            val phases = rig.recordPhases()

            rig.nowPlaying.reload()
            runCurrent()
            rig.engine.emit(EngineState.Buffering)
            runCurrent()
            advanceTimeBy(10.milliseconds)

            assertEquals(false, Phase.Reconnecting in phases, "$phases")
        }

    @Test
    fun backoffStopsGrowingAtThirtySeconds() =
        runTest {
            val rig = playing()
            // Tries 1 to 6 wait 1, 2, 4, 8, 16 and 30 s; each fails again.
            for ((i, wait) in listOf(1, 2, 4, 8, 16, 30).withIndex()) {
                rig.engine.emit(EngineState.Failed(EngineError.Network))
                runCurrent()
                advanceTimeBy(wait * 1_000L + 100)
                assertEquals(i + 2, rig.source.calls, "try ${i + 1}")
            }

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(29_900)
            assertEquals(7, rig.source.calls)
            advanceTimeBy(200)
            assertEquals(8, rig.source.calls)
        }

    @Test
    fun openCancelsAPendingRetry() =
        runTest {
            val rig = playing()
            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()

            rig.watch(PlayerRig.OTHER)
            advanceTimeBy(1.minutes)

            assertEquals(2, rig.source.calls)
            assertEquals(PlayerRig.OTHER, rig.state.stream)
        }

    @Test
    fun resyncWhileReconnectingRetriesAtOnce() =
        runTest {
            val rig = playing()
            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(1_100.milliseconds)
            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            assertEquals(2, rig.source.calls)

            // The next try is 2 s away; coming back to the app doesn't wait for it.
            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(3, rig.source.calls)
            rig.emit(EngineState.Playing)
            advanceTimeBy(1.minutes)
            assertEquals(3, rig.source.calls)
        }

    private companion object {
        val TIMEOUT = Outcome.Failure(LurkError.Timeout)
    }
}
