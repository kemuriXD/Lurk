package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.OTHER
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Nothing starts by itself after a pause, whatever the stream was doing when the pause came. */
class NowPlayingPauseTest {
    @Test
    fun aPauseWhileItResolvesOpensItPaused() =
        runTest {
            val rig = PlayerRig(this)
            val gate = CompletableDeferred<Unit>()
            rig.source.onGrant = { gate.await() }
            rig.open()

            rig.run { pause() }
            assertTrue(rig.state.paused)
            gate.complete(Unit)
            rig.wait(5.minutes)

            assertFalse(rig.lastStart().play)
            assertEquals(1, rig.source.calls)
            assertEquals(0, rig.engine.playCalls)
        }

    @Test
    fun aPauseDuringThePrepareIsRepeatedAfterIt() =
        runTest {
            // The prepare was told to play, and may only now have loaded the stream.
            val rig = PlayerRig(this)
            val gate = CompletableDeferred<Unit>()
            rig.engine.onPrepare = { gate.await() }
            rig.open()

            rig.run { pause() }
            val before = rig.engine.pauseCalls
            gate.complete(Unit)
            rig.wait(5.minutes)

            assertEquals(before + 1, rig.engine.pauseCalls)
            assertEquals(1, rig.source.calls)
        }

    @Test
    fun aPauseWhileItWaitsToReconnectComesBackPaused() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Failed(EngineError.Network))

            rig.run { pause() }
            rig.wait(5.minutes)

            assertEquals(2, rig.engine.prepared.size)
            assertFalse(rig.lastStart().play)
            assertTrue(rig.state.paused)
        }

    @Test
    fun aPauseDuringAStuckReloadComesBackPaused() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            val gate = CompletableDeferred<Unit>()
            rig.source.onGrant = { gate.await() }
            rig.emit(EngineState.Buffering)
            rig.wait(10.seconds)
            assertEquals(2, rig.source.calls)

            rig.run { pause() }
            gate.complete(Unit)
            rig.wait(5.minutes)

            assertFalse(rig.lastStart().play)
            assertEquals(2, rig.source.calls)
        }

    @Test
    fun aPauseDuringTheLiveCheckComesBackPaused() =
        runTest {
            val rig = PlayerRig(this)
            val answer = CompletableDeferred<Outcome<Boolean>>()
            rig.live = { answer.await() }
            rig.watch()
            rig.emit(EngineState.Ended)

            rig.run { pause() }
            answer.complete(Outcome.Success(true))
            rig.wait(5.minutes)

            assertEquals(2, rig.engine.prepared.size)
            assertFalse(rig.lastStart().play)
        }

    @Test
    fun aPlayAfterThePauseCountsAgainWhileReconnecting() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Failed(EngineError.Network))
            rig.run { pause() }

            rig.run { play() }
            assertFalse(rig.state.paused)
            rig.wait(1.seconds)

            assertTrue(rig.lastStart().play)
        }

    @Test
    fun aReturnThatPlaysCountsWhileReconnecting() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Failed(EngineError.Network))
            rig.run { pause() }

            rig.run { resync(play = true) }

            assertEquals(2, rig.engine.prepared.size)
            assertTrue(rig.lastStart().play)
        }

    @Test
    fun aReturnThatPlaysCountsWhileBuffering() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.run { pause() }

            rig.run { resync(play = true) }

            assertEquals(1, rig.engine.playCalls)
            assertFalse(rig.state.paused)
        }

    @Test
    fun aNewStreamIsNotPaused() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.run { pause() }
            rig.emit(EngineState.Paused)

            rig.open(OTHER)

            assertFalse(rig.state.paused)
            assertTrue(rig.lastStart().play)
        }

    @Test
    fun aLateReportOfPlayingDoesNotUndoThePause() =
        runTest {
            // The engine started just before the pause, and says so just after it.
            val rig = PlayerRig(this)
            rig.open()
            rig.run { pause() }
            rig.emit(EngineState.Playing)

            assertTrue(rig.state.paused)
            rig.emit(EngineState.Failed(EngineError.Network))
            rig.wait(5.seconds)

            assertFalse(rig.lastStart().play)
        }
}
