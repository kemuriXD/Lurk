package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.OTHER
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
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

    private fun PlayerRig.behind() = nowPlaying.behindLive.value

    private fun PlayerRig.behindBy(latency: Duration) {
        watch()
        engine.stats.value = stats(latency)
        wait(Duration.ZERO)
        assertTrue(behind())
    }
}
