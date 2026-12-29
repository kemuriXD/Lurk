package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.playback.CodecSupport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A stream is over only when its service says so. Being live, or no answer, means another try, and three at most. */
class NowPlayingEndedTest {
    @Test
    fun endedNeedsANoFromTheService() =
        runTest {
            val rig = PlayerRig(this)
            val answer = CompletableDeferred<Outcome<Boolean>>()
            rig.live = { answer.await() }
            rig.watch()

            rig.emit(EngineState.Ended)
            assertEquals(Phase.Reconnecting, rig.state.phase)
            answer.complete(Outcome.Success(false))
            rig.wait(1.minutes)

            assertEquals(Phase.Ended, rig.state.phase)
            assertEquals(listOf(PlayerRig.STREAM.channel), rig.liveChecks)
            assertEquals(1, rig.source.calls)
        }

    @Test
    fun aWatchedStreamWithoutAPlaylistNeedsANoToo() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.source.next = { GONE }

            rig.emit(EngineState.Failed(EngineError.Network))
            rig.wait(1.seconds)

            assertEquals(1, rig.liveChecks.size)
            assertEquals(Phase.Ended, rig.state.phase)
            assertEquals(2, rig.source.calls)
        }

    @Test
    fun stillLiveMeansReconnect() =
        runTest {
            val rig = PlayerRig(this)
            rig.live = { Outcome.Success(true) }
            rig.watch()

            rig.emit(EngineState.Ended)
            assertEquals(Phase.Reconnecting, rig.state.phase)
            rig.wait(1.seconds)
            assertEquals(2, rig.source.calls)
            assertTrue(rig.lastStart().play)
            rig.emit(EngineState.Playing)

            assertEquals(Phase.Playing, rig.state.phase)
        }

    @Test
    fun threeTriesThenWontPlay() =
        runTest {
            val rig = PlayerRig(this)
            rig.live = { Outcome.Success(true) }
            rig.watch()
            rig.source.next = { GONE }
            val phases = rig.recordPhases()

            rig.emit(EngineState.Ended)
            rig.wait(5.minutes)

            assertEquals(Phase.Failed(LurkError.Unexpected), rig.state.phase)
            assertEquals(1 + 3, rig.source.calls)
            assertFalse(Phase.Ended in phases || Phase.Offline in phases, "$phases")
        }

    @Test
    fun noAnswerIsNotAnEnd() =
        runTest {
            val rig = PlayerRig(this)
            rig.live = { Outcome.Failure(LurkError.Timeout) }
            rig.watch()
            rig.source.next = { GONE }
            val phases = rig.recordPhases()

            rig.emit(EngineState.Ended)
            rig.wait(5.minutes)

            assertEquals(Phase.Failed(LurkError.Unexpected), rig.state.phase)
            assertEquals(1 + 3, rig.source.calls)
            assertFalse(Phase.Ended in phases || Phase.Offline in phases, "$phases")
        }

    @Test
    fun aNoAfterTheLastTryIsStillAnEnd() =
        runTest {
            val rig = PlayerRig(this)
            rig.live = { call -> Outcome.Success(call < 3) }
            rig.watch()
            rig.source.next = { GONE }

            rig.emit(EngineState.Ended)
            rig.wait(5.minutes)

            assertEquals(Phase.Ended, rig.state.phase)
            assertEquals(4, rig.liveChecks.size)
        }

    @Test
    fun aQuestionThatHangsCountsAsNoAnswer() =
        runTest {
            val rig = PlayerRig(this)
            rig.live = { awaitCancellation() }
            rig.watch()

            rig.emit(EngineState.Ended)
            rig.wait(10.seconds)
            assertEquals(1, rig.source.calls)
            rig.wait(1.seconds)

            assertEquals(2, rig.source.calls)
        }

    @Test
    fun aGlimpseOfAPictureIsNotAFreshStart() =
        runTest {
            // The leftovers of a stream that is over play for a moment each time, while the service still says live.
            val rig = PlayerRig(this)
            rig.live = { Outcome.Success(true) }
            rig.watch()

            repeat(4) {
                rig.emit(EngineState.Playing)
                rig.wait(3.seconds)
                rig.emit(EngineState.Ended)
                rig.wait(10.seconds)
            }

            assertEquals(Phase.Failed(LurkError.Unexpected), rig.state.phase)
            assertEquals(1 + 3, rig.source.calls)
        }

    @Test
    fun aSteadyMinuteGivesThreeNewTries() =
        runTest {
            val rig = PlayerRig(this)
            rig.live = { Outcome.Success(true) }
            rig.watch()

            repeat(6) { i ->
                rig.wait(1.minutes)
                rig.emit(EngineState.Ended)
                rig.wait(1.seconds)
                assertEquals(i + 2, rig.source.calls)
                rig.emit(EngineState.Playing)
            }

            assertEquals(Phase.Playing, rig.state.phase)
        }

    @Test
    fun anEndWhilePausedComesBackPaused() =
        runTest {
            val rig = PlayerRig(this)
            rig.live = { Outcome.Success(true) }
            rig.watch()
            rig.emit(EngineState.Paused)

            rig.emit(EngineState.Ended)
            rig.wait(1.seconds)

            assertEquals(2, rig.engine.prepared.size)
            assertFalse(rig.lastStart().play)
        }

    @Test
    fun anEndWhileOfflineWaitsForTheNetwork() =
        runTest {
            val rig = PlayerRig(this)
            rig.live = { Outcome.Failure(LurkError.Offline) }
            rig.watch()
            rig.network.isOnline.value = false

            rig.emit(EngineState.Ended)
            rig.wait(5.minutes)
            assertEquals(Phase.Reconnecting, rig.state.phase)
            assertEquals(1, rig.source.calls)
            rig.network.isOnline.value = true
            rig.wait(1.seconds)

            assertEquals(2, rig.source.calls)
        }

    @Test
    fun theViewersReloadOfAWatchedStreamStillAsks() =
        runTest {
            val rig = PlayerRig(this)
            rig.live = { Outcome.Failure(LurkError.Timeout) }
            rig.watch()
            rig.source.next = { GONE }

            rig.run { reload() }

            assertEquals(1, rig.liveChecks.size)
            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun aCodecFallbackOfAWatchedStreamStillAsks() =
        runTest {
            val rig = PlayerRig(this, CodecSupport(av1 = false, hevc = true))
            rig.live = { Outcome.Success(true) }
            rig.watch()
            rig.source.next = { GONE }

            rig.emit(EngineState.Failed(EngineError.Decoder(VideoCodec.HEVC)))

            assertEquals(1, rig.liveChecks.size)
            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun aStreamThatWasNeverWatchedIsNotAskedAbout() =
        runTest {
            val rig = PlayerRig(this)
            rig.source.next = { GONE }

            rig.open()

            assertEquals(Phase.Offline, rig.state.phase)
            assertTrue(rig.liveChecks.isEmpty())
        }

    private companion object {
        val GONE = Outcome.Failure(LurkError.NotFound)
    }
}
