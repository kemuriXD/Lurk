package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.OTHER
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The target is 5 s behind live in 2 s segments, so more than 7 s is behind. */
class NowPlayingBehindLiveTest {
    @Test
    fun followsTheDistanceFromLive() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            assertFalse(rig.behind())

            rig.engine.stats.value = stats(latency = 7.seconds)
            rig.wait(Duration.ZERO)
            assertFalse(rig.behind())
            rig.engine.stats.value = stats(latency = 8.seconds)
            rig.wait(Duration.ZERO)
            assertTrue(rig.behind())
            rig.engine.stats.value = stats(latency = 5.seconds)
            rig.wait(Duration.ZERO)
            assertFalse(rig.behind())
        }

    @Test
    fun followsTheTargetToo() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.engine.stats.value = stats(latency = 8.seconds)
            rig.wait(Duration.ZERO)

            // A stall moves the target one segment back, and 8 s is close enough to that one.
            rig.engine.stall()
            rig.wait(Duration.ZERO)

            assertFalse(rig.behind())
        }

    /** One that can only come within 10 s is not behind until it is a segment further than that. */
    @Test
    fun aPlayerThatStaysFurtherBackIsNotBehind() =
        runTest {
            val rig = PlayerRig(this)
            rig.engine.nearest = { target, segment -> target + segment * 2.5 }
            rig.watch()

            rig.engine.stats.value = stats(latency = 12.seconds)
            rig.wait(Duration.ZERO)
            assertFalse(rig.behind())
            assertEquals(0, rig.engine.seekToLiveCalls)
            rig.engine.stats.value = stats(latency = 13.seconds)
            rig.wait(Duration.ZERO)
            assertTrue(rig.behind())
        }

    @Test
    fun aNewStreamIsNotBehindBecauseTheLastOneWas() =
        runTest {
            val rig = PlayerRig(this)
            rig.behindBy(30.seconds)

            rig.open(OTHER)
            assertFalse(rig.behind())
            rig.engine.stats.value = stats(latency = 31.seconds)
            rig.wait(Duration.ZERO)

            assertFalse(rig.behind())
        }

    @Test
    fun aStreamThatStoppedIsNotBehind() =
        runTest {
            val ends =
                listOf<PlayerRig.() -> Unit>(
                    { run { stop() } },
                    { emit(EngineState.Ended) },
                    { emit(EngineState.Failed(EngineError.Network)) },
                )
            val rig = PlayerRig(this)
            for (end in ends) {
                rig.behindBy(30.seconds)
                rig.end()
                assertFalse(rig.behind())
            }
        }

    /** The player is asked to go to live, and its last numbers are still those of the place it leaves. */
    @Test
    fun playingAfterAPauseIsNotBehindWhileItGoesToLive() =
        runTest {
            val rig = PlayerRig(this)
            val seen = rig.recordBehind()
            rig.watch()
            rig.run { pause() }
            rig.emit(EngineState.Paused)
            rig.engine.stats.value = stats(latency = 20.seconds)

            rig.run { play() }
            rig.emit(EngineState.Playing)
            rig.engine.stats.value = stats(latency = 21.seconds)
            rig.emit(EngineState.Buffering)
            rig.wait(8.seconds)
            rig.emit(EngineState.Playing)
            rig.wait(1.seconds)
            rig.engine.stats.value = stats(latency = 5.seconds)
            rig.wait(10.seconds)
            assertEquals(listOf(false), seen)

            rig.engine.stats.value = stats(latency = 8.seconds)
            rig.wait(Duration.ZERO)
            assertTrue(rig.behind(), "from here on it has fallen behind by itself")
        }

    @Test
    fun soItIsWhenTheSystemPlaysIt() =
        runTest {
            val rig = PlayerRig(this)
            val seen = rig.recordBehind()
            rig.watch()
            rig.emit(EngineState.Paused)
            rig.engine.stats.value = stats(latency = 20.seconds)
            rig.emit(EngineState.Playing)
            rig.wait(1.seconds)
            rig.engine.stats.value = stats(latency = 5.seconds)
            rig.wait(1.seconds)

            assertEquals(listOf(false), seen)
        }

    @Test
    fun aPlayerThatDoesNotGetToLiveIsBehindInTheEnd() =
        runTest {
            val rig = PlayerRig(this)
            rig.watch()
            rig.emit(EngineState.Paused)
            rig.engine.stats.value = stats(latency = 20.seconds)
            rig.run { play() }
            rig.emit(EngineState.Playing)

            rig.wait(LiveDistance.TO_LIVE - 1.milliseconds)
            assertFalse(rig.behind())
            rig.wait(1.milliseconds)
            assertTrue(rig.behind())
        }

    /** The press has done its work at once. */
    @Test
    fun aJumpToLiveIsNotBehindWhileItRuns() =
        runTest {
            val rig = PlayerRig(this)
            rig.behindBy(30.seconds)

            rig.run { resync(play = true) }

            assertFalse(rig.behind())
            assertEquals(1, rig.engine.seekToLiveCalls)
        }

    private fun PlayerRig.behind() = nowPlaying.behindLive.value

    private fun PlayerRig.behindBy(latency: Duration) {
        watch()
        engine.stats.value = stats(latency)
        wait(Duration.ZERO)
        assertTrue(behind())
    }
}
