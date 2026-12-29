package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.OTHER
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The latest tap wins whatever is being waited for, and what it replaced leaves nothing behind. */
class NowPlayingLatestTapTest {
    /** How many jobs a stream has that was opened and plays. */
    private var watching = 0

    @Test
    fun aStopDuringAnyWaitLeavesNothing() =
        duringEveryWait { name, rig, release ->
            val calls = rig.source.calls
            val prepares = rig.engine.prepared.size

            rig.run { stop() }
            release()
            rig.wait(10.minutes)

            assertEquals(NowPlayingState(), rig.state, name)
            assertEquals(EngineState.Idle, rig.engine.state.value, name)
            assertEquals(calls, rig.source.calls, name)
            assertEquals(prepares, rig.engine.prepared.size, name)
            assertEquals(0, rig.engine.playCalls, name)
            assertEquals(IDLE, rig.running(), name)
            assertFalse(rig.nowPlaying.behindLive.value, name)
        }

    @Test
    fun anOpenDuringAnyWaitPlaysOnlyTheNewStream() =
        duringEveryWait { name, rig, release ->
            val calls = rig.source.calls
            val prepares = rig.engine.prepared.size

            rig.open(OTHER)
            release()
            rig.emit(EngineState.Playing)
            rig.wait(10.minutes)

            assertEquals(OTHER, rig.state.stream, name)
            assertEquals(Phase.Playing, rig.state.phase, name)
            assertEquals(calls + 1, rig.source.calls, name)
            assertEquals(prepares + 1, rig.engine.prepared.size, name)
            assertEquals(OTHER.channel, rig.engine.current.channel, name)
            assertEquals(watching, rig.running(), name)
        }

    @Test
    fun aReloadDuringAnyWaitIsTheOnlyOne() =
        duringEveryWait { name, rig, release ->
            val calls = rig.source.calls

            rig.run { reload() }
            release()
            rig.emit(EngineState.Playing)
            rig.wait(10.minutes)

            assertEquals(Phase.Playing, rig.state.phase, name)
            assertEquals(calls + 1, rig.source.calls, name)
            assertEquals(watching, rig.running(), name)
        }

    @Test
    fun aStreamThatIsOverLeavesNothing() {
        val ends =
            mapOf<String, PlayerRig.() -> Unit>(
                "ended" to { emit(EngineState.Ended) },
                "broken" to { emit(EngineState.Failed(EngineError.Source)) },
                "refused" to {
                    source.next = { Outcome.Failure(LurkError.IntegrityRequired) }
                    run { reload() }
                },
                "gone" to {
                    source.next = { Outcome.Failure(LurkError.NotFound) }
                    open(OTHER)
                },
            )
        for ((name, end) in ends) {
            runTest {
                val rig = PlayerRig(this)
                rig.watch()
                rig.end()
                assertEquals(IDLE, rig.running(), name)
            }
        }
    }

    /** Runs [check] once for each thing a stream can be waiting for. Its last argument lets that wait finish. */
    private fun duringEveryWait(check: (name: String, rig: PlayerRig, release: () -> Unit) -> Unit) {
        runTest { watching = PlayerRig(this).apply { watch() }.running() }
        assertTrue(watching > IDLE)
        for ((name, reach) in WAITS) {
            runTest {
                val rig = PlayerRig(this)
                val gate = CompletableDeferred<Unit>()
                rig.reach(gate)
                check(name, rig) {
                    gate.complete(Unit)
                    rig.network.isOnline.value = true
                    rig.wait(1.milliseconds)
                }
            }
        }
    }

    private companion object {
        /** Waits like a callback of the system does: a cancelled caller still gets the answer. */
        suspend fun CompletableDeferred<Unit>.waitForGood() =
            suspendCoroutine { waiting -> invokeOnCompletion { waiting.resume(Unit) } }

        /** The collector of the engine's stop requests, which lives as long as the app. */
        const val IDLE = 1

        val WAITS =
            mapOf<String, PlayerRig.(gate: CompletableDeferred<Unit>) -> Unit>(
                "resolve" to { gate ->
                    source.onGrant = { call -> if (call == 0) gate.await() }
                    open()
                },
                "prepare" to { gate ->
                    engine.onPrepare = { call -> if (call == 0) gate.await() }
                    open()
                },
                "stuck" to {
                    watch()
                    emit(EngineState.Buffering)
                    wait(5.seconds)
                },
                "stuck and offline" to {
                    watch()
                    network.isOnline.value = false
                    emit(EngineState.Buffering)
                    wait(30.seconds)
                    network.isOnline.value = true
                    network.isOnline.value = false
                },
                "retry" to {
                    watch()
                    emit(EngineState.Failed(EngineError.Network))
                },
                "network" to {
                    watch()
                    network.isOnline.value = false
                    emit(EngineState.Failed(EngineError.Network))
                },
                "resolve of a reconnect" to { gate ->
                    watch()
                    source.onGrant = { call -> if (call == 1) gate.await() }
                    emit(EngineState.Failed(EngineError.Network))
                    wait(1.seconds)
                },
                "resolve that can't be cancelled" to { gate ->
                    source.onGrant = { call -> if (call == 0) gate.waitForGood() }
                    source.next = { call ->
                        if (call == 0) {
                            Outcome.Failure(LurkError.IntegrityRequired)
                        } else {
                            Outcome.Success(FakePlaybackSource.grantFor(call))
                        }
                    }
                    open()
                },
                "live check that can't be cancelled" to { gate ->
                    live = {
                        gate.waitForGood()
                        Outcome.Success(true)
                    }
                    watch()
                    emit(EngineState.Ended)
                },
                "live check" to { gate ->
                    live = {
                        gate.await()
                        Outcome.Success(true)
                    }
                    watch()
                    emit(EngineState.Ended)
                },
            )
    }
}
