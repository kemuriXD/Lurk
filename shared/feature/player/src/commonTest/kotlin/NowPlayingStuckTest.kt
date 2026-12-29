package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import io.github.kemurixd.lurk.playback.CodecSupport
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A stream that shows no picture is loaded again by itself, unless something else already does or nobody watches. */
class NowPlayingStuckTest {
    @Test
    fun reloadsAfterTenSecondsWithoutAPicture() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()

            rig.emit(EngineState.Buffering)
            rig.wait(9.seconds)
            assertEquals(1, rig.source.calls)

            rig.wait(1.seconds)
            assertEquals(2, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)
            assertTrue(rig.lastStart().play)
        }

    @Test
    fun waitsLongerEachTime() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)

            listOf(10, 20, 40, 60, 60).forEachIndexed { i, wait ->
                rig.wait(wait.seconds - 1.milliseconds)
                assertEquals(i + 1, rig.source.calls, "too early after $wait s")
                rig.wait(1.milliseconds)
                assertEquals(i + 2, rig.source.calls, "nothing after $wait s")
            }
        }

    @Test
    fun givesUpAfterFiveReloadsWithoutAPicture() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.emit(EngineState.Buffering)

            // 10, 20, 40, 60 and 60 s before the reloads, and 60 s after the last one.
            rig.wait(250.seconds - 1.milliseconds)
            assertEquals(Phase.Reconnecting, rig.state.phase)
            rig.wait(1.milliseconds)
            assertEquals(Phase.Failed(LurkError.Unexpected), rig.state.phase)
            rig.wait(10.minutes)
            assertEquals(6, rig.source.calls)

            // "Try again" gets all the tries again.
            rig.run { reload() }
            rig.wait(10.seconds)
            assertEquals(8, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun aPictureInBetweenGivesAllTheTriesBack() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(190.seconds)
            assertEquals(6, rig.source.calls)

            rig.emit(EngineState.Playing)
            rig.emit(EngineState.Buffering)
            rig.wait(190.seconds)

            assertEquals(11, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun waitingForTheNetworkUsesUpNoTries() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(190.seconds)
            assertEquals(6, rig.source.calls)

            rig.network.isOnline.value = false
            rig.wait(60.minutes)
            assertEquals(Phase.Reconnecting, rig.state.phase)
            assertEquals(6, rig.source.calls)

            rig.network.isOnline.value = true
            rig.wait(0.seconds)
            assertEquals(7, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun aPictureResetsTheWait() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(10.seconds)
            rig.emit(EngineState.Playing)
            rig.wait(60.seconds)
            assertEquals(2, rig.source.calls)

            rig.emit(EngineState.Buffering)
            rig.wait(10.seconds)

            assertEquals(3, rig.source.calls)
        }

    @Test
    fun aPausedStreamIsNotReloaded() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(5.seconds)

            // The viewer pauses, and the engine never says so.
            rig.run { pause() }
            rig.wait(5.minutes)
            assertEquals(1, rig.source.calls)

            // The system pauses.
            rig.run { play() }
            rig.wait(5.seconds)
            rig.emit(EngineState.Paused)
            rig.wait(5.minutes)
            assertEquals(1, rig.source.calls)
        }

    @Test
    fun aStreamOpenedPausedIsNotReloaded() =
        runTest {
            val rig = PlayerRig(this)

            rig.run { open(PlayerRig.STREAM, play = false) }
            rig.wait(5.minutes)

            assertEquals(1, rig.source.calls)
        }

    @Test
    fun playingAPausedStreamWaitsTheFullTimeAgain() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(5.seconds)
            rig.run { pause() }
            rig.wait(3.seconds)

            rig.run { play() }
            rig.wait(9.seconds)
            assertEquals(1, rig.source.calls)
            rig.wait(1.seconds)

            assertEquals(2, rig.source.calls)
            assertTrue(rig.lastStart().play)
        }

    @Test
    fun aStreamStartedFromTheSystemControlsIsReloadedToo() =
        runTest {
            // The media controls talk to the engine: only its state says that the viewer plays again.
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Paused)
            assertTrue(rig.state.paused)
            rig.emit(EngineState.Playing)
            assertFalse(rig.state.paused)

            rig.emit(EngineState.Buffering)
            rig.wait(10.seconds)

            assertEquals(2, rig.source.calls)
            assertTrue(rig.lastStart().play)
        }

    @Test
    fun offlineWaitsForTheNetworkInstead() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(5.seconds)
            rig.network.isOnline.value = false

            rig.wait(5.minutes)
            assertEquals(1, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)

            rig.network.isOnline.value = true
            rig.wait(5.seconds)
            assertEquals(2, rig.source.calls)
        }

    @Test
    fun aShortNetworkDropKeepsTheWait() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(2.seconds)
            rig.network.isOnline.value = false
            rig.wait(3.seconds)
            rig.network.isOnline.value = true

            rig.wait(4.seconds)
            assertEquals(1, rig.source.calls)
            rig.wait(1.seconds)
            assertEquals(2, rig.source.calls)
        }

    @Test
    fun aStreamThatNeverStartsIsReloadedToo() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()

            rig.wait(9.seconds)
            assertEquals(1, rig.source.calls)
            assertEquals(Phase.Buffering, rig.state.phase)
            rig.wait(1.seconds)

            assertEquals(2, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun aPrepareThatNeverReturnsIsReloadedToo() =
        runTest {
            val rig = PlayerRig(this)
            rig.engine.onPrepare = { call -> if (call == 0) awaitCancellation() }
            rig.open()

            rig.wait(10.seconds)

            assertEquals(2, rig.engine.prepared.size)
            assertEquals(1, rig.engine.mostConcurrentPrepares)
        }

    @Test
    fun aSlowServiceIsNotCutOff() =
        runTest {
            // Only the player can be stuck; a question to the service has its own time limit.
            val rig = PlayerRig(this)
            rig.source.onGrant = { call -> if (call == 0) delay(25.seconds) }
            rig.open()

            rig.wait(25.seconds)
            assertEquals(1, rig.source.calls)
            assertEquals(1, rig.engine.prepared.size)
            rig.wait(9.seconds)
            assertEquals(1, rig.source.calls)
            rig.wait(1.seconds)
            assertEquals(2, rig.source.calls)
        }

    @Test
    fun aNetworkFailureDuringTheWaitReconnectsOnce() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(8.seconds)

            rig.emit(EngineState.Failed(EngineError.Network))
            rig.wait(1.seconds)
            assertEquals(2, rig.source.calls)

            // The first wait would have ended now. The new one counts from the reconnect.
            rig.wait(9.seconds)
            assertEquals(2, rig.source.calls)
            rig.wait(1.seconds)
            assertEquals(3, rig.source.calls)
        }

    @Test
    fun aNetworkFailureAtTheSameMomentReloadsOnce() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(10.seconds - 1.milliseconds)

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            rig.wait(1.milliseconds)
            rig.wait(5.seconds)

            assertEquals(2, rig.source.calls)
            assertEquals(2, rig.engine.prepared.size)
        }

    @Test
    fun aFailureWhileOfflineStillReloadsOnce() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.network.isOnline.value = false
            rig.emit(EngineState.Buffering)
            rig.wait(30.seconds)
            rig.emit(EngineState.Failed(EngineError.Network))
            rig.wait(30.seconds)
            assertEquals(1, rig.source.calls)

            rig.network.isOnline.value = true
            rig.wait(5.seconds)

            assertEquals(2, rig.source.calls)
            assertEquals(2, rig.engine.prepared.size)
        }

    @Test
    fun aReloadThatFailsIsTriedAgain() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.source.next = { call ->
                if (call ==
                    1
                ) {
                    Outcome.Failure(LurkError.Timeout)
                } else {
                    Outcome.Success(FakePlaybackSource.grantFor(call))
                }
            }

            rig.emit(EngineState.Buffering)
            rig.wait(10.seconds)
            assertEquals(Phase.Reconnecting, rig.state.phase)
            rig.wait(1.seconds)

            assertEquals(3, rig.source.calls)
            assertEquals(2, rig.engine.prepared.size)
        }

    @Test
    fun aCodecFallbackStartsTheWaitAgain() =
        runTest {
            val rig = PlayerRig(this, CodecSupport(av1 = false, hevc = true))
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(8.seconds)

            rig.emit(EngineState.Failed(EngineError.Decoder(VideoCodec.HEVC)))
            assertEquals(2, rig.source.calls)
            rig.wait(9.seconds)
            assertEquals(2, rig.source.calls)
            rig.wait(1.seconds)

            assertEquals(3, rig.source.calls)
            assertEquals(CodecSupport.H264_ONLY, rig.source.codecsSeen.last())
        }

    @Test
    fun aCodecFallbackDuringAReloadStillReconnects() =
        runTest {
            val rig = PlayerRig(this, CodecSupport(av1 = false, hevc = true))
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(10.seconds)
            rig.source.next = { call ->
                if (call ==
                    2
                ) {
                    Outcome.Failure(LurkError.Timeout)
                } else {
                    Outcome.Success(FakePlaybackSource.grantFor(call))
                }
            }

            rig.emit(EngineState.Failed(EngineError.Decoder(VideoCodec.HEVC)))
            assertEquals(3, rig.source.calls)
            assertEquals(Phase.Reconnecting, rig.state.phase)
            rig.wait(1.seconds)

            assertEquals(4, rig.source.calls)
            // One reload has passed without a picture, so the next wait is still the longer one.
            rig.wait(19.seconds)
            assertEquals(4, rig.source.calls)
            rig.wait(1.seconds)
            assertEquals(5, rig.source.calls)
        }

    @Test
    fun aReloadKeepsTheViewersChoices() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.run {
                selectVariant(rig.state.variants.first { it.height == 720 })
                setSpeed(1.5f)
            }

            rig.emit(EngineState.Buffering)
            rig.wait(10.seconds)

            assertEquals(720, rig.lastStart().variant?.height)
            assertEquals(1.5f, rig.lastStart().speed)
        }

    @Test
    fun theViewersReloadStartsTheWaitsAgain() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Buffering)
            rig.wait(10.seconds)
            rig.wait(15.seconds)

            rig.run { reload() }
            assertEquals(3, rig.source.calls)
            rig.wait(9.seconds)
            assertEquals(3, rig.source.calls)
            rig.wait(1.seconds)

            assertEquals(4, rig.source.calls)
        }
}
