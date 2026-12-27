package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Kick's segment length, and with it the live target, is only known from the engine's stats. A stream that is loaded
 * first and moved afterwards throws away what it has loaded.
 */
class KickStartTest {
    private val kick = testStream(Platform.KICK)
    private val otherKick = testStream(Platform.KICK, login = "streamer2", displayName = "Streamer Two")
    private val farBehind = stats(latency = 20.seconds, segment = 2.seconds)

    private fun TestScope.rig() = PlayerRig(this, source = FakePlaybackSource(Platform.KICK))

    private fun PlayerRig.report(stats: PlaybackStats?) {
        engine.stats.value = stats
        wait(Duration.ZERO)
    }

    /** Plays, and has just been moved to live by the app. */
    private fun PlayerRig.jump() {
        watch(kick)
        report(farBehind)
        assertEquals(1, engine.seekToLiveCalls)
    }

    @Test
    fun theTargetIsTakenBeforeTheFirstPicture() =
        runTest {
            val rig = rig()
            rig.open(kick)

            rig.report(farBehind)

            assertEquals(5.seconds, rig.lastTarget())
            assertEquals(1, rig.engine.seekToLiveCalls)
            // Nothing is on screen that could be behind.
            assertFalse(rig.nowPlaying.behindLive.value)
        }

    @Test
    fun theFirstPictureDoesNotMoveItAgain() =
        runTest {
            val rig = rig()
            rig.open(kick)
            rig.report(farBehind)

            rig.emit(EngineState.Playing)
            rig.report(stats(latency = 6.seconds, segment = 2.seconds))

            assertEquals(1, rig.engine.seekToLiveCalls)
        }

    /** A player that only knows its distance once it plays starts at live by itself. */
    @Test
    fun withoutADistanceTheTargetIsTakenAndNothingIsMoved() =
        runTest {
            val rig = rig()
            rig.open(kick)

            rig.report(farBehind.copy(latency = null))

            assertEquals(5.seconds, rig.lastTarget())
            assertEquals(0, rig.engine.seekToLiveCalls)
        }

    @Test
    fun theNextChannelWaitsForStatsOfItsOwn() =
        runTest {
            val rig = rig()
            rig.jump()

            rig.open(otherKick)
            assertNull(rig.lastTarget())
            assertEquals(1, rig.engine.seekToLiveCalls)

            rig.report(null)
            rig.report(farBehind)
            assertEquals(5.seconds, rig.lastTarget())
            assertEquals(2, rig.engine.seekToLiveCalls)
        }

    @Test
    fun aReloadTakesTheTargetBeforeItsFirstPictureToo() =
        runTest {
            val rig = rig()
            rig.jump()

            rig.run { reload() }
            rig.report(stats(latency = 19.seconds, segment = 2.seconds))

            assertEquals(5.seconds, rig.lastTarget())
            assertEquals(2, rig.engine.seekToLiveCalls)
        }

    @Test
    fun twitchHasItsTargetFromTheStartAndIsNotMoved() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            assertEquals(5.seconds, rig.lastStart().tuning.targetOffset)

            rig.report(farBehind)

            assertEquals(0, rig.engine.seekToLiveCalls)
            assertEquals(emptyList(), rig.engine.liveTunings)
        }

    @Test
    fun theJumpToLiveIsNotReconnecting() =
        runTest {
            val rig = rig()
            rig.jump()

            rig.emit(EngineState.Buffering)
            rig.wait(4.seconds)

            assertEquals(Phase.Buffering, rig.state.phase)
        }

    @Test
    fun aStallDuringTheJumpIs() =
        runTest {
            val rig = rig()
            rig.jump()
            rig.emit(EngineState.Buffering)
            rig.wait(2.seconds)

            rig.engine.stall()
            rig.wait(2.seconds)
            assertEquals(Phase.Buffering, rig.state.phase)
            rig.wait(1.seconds)

            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun aStallAfterTheJumpIs() =
        runTest {
            val rig = rig()
            rig.jump()
            rig.emit(EngineState.Buffering)
            rig.emit(EngineState.Playing)

            rig.emit(EngineState.Buffering)
            rig.wait(3.seconds)

            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    /** What was jumped to had been loaded already, so there was nothing to wait for. */
    @Test
    fun aStallAfterAJumpWithoutAWaitIs() =
        runTest {
            val rig = rig()
            rig.jump()
            rig.wait(30.seconds)

            rig.engine.stall()
            rig.emit(EngineState.Buffering)
            rig.wait(3.seconds)

            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun losingTheNetworkDuringTheJumpIsSaidAtOnce() =
        runTest {
            val rig = rig()
            rig.jump()
            rig.emit(EngineState.Buffering)

            rig.network.isOnline.value = false
            rig.wait(Duration.ZERO)

            assertEquals(Phase.Reconnecting, rig.state.phase)
        }

    @Test
    fun aJumpThatNeverArrivesIsLoadedAgain() =
        runTest {
            val rig = rig()
            rig.jump()
            rig.emit(EngineState.Buffering)

            rig.wait(NowPlaying.STUCK_FIRST)

            assertEquals(Phase.Reconnecting, rig.state.phase)
            assertEquals(2, rig.engine.prepared.size)
        }

    @Test
    fun comingBackToLiveAfterBeingAwayIsNotReconnecting() =
        runTest {
            val rig = rig()
            rig.jump()
            rig.report(stats(latency = 40.seconds, segment = 2.seconds))

            rig.run { resync() }
            assertEquals(2, rig.engine.seekToLiveCalls)
            rig.emit(EngineState.Buffering)
            rig.wait(4.seconds)

            assertEquals(Phase.Buffering, rig.state.phase)
        }

    /** The player goes back to live by itself then, whoever pressed play. */
    @Test
    fun playingOnAfterAPauseIsNotReconnecting() =
        runTest {
            val rig = rig()
            rig.watch(kick)
            rig.emit(EngineState.Paused)
            rig.wait(40.seconds)

            rig.emit(EngineState.Buffering)
            rig.wait(4.seconds)

            assertEquals(Phase.Buffering, rig.state.phase)
        }

    @Test
    fun aStallWhilePlayingOnAfterAPauseIs() =
        runTest {
            val rig = rig()
            rig.watch(kick)
            rig.emit(EngineState.Paused)
            rig.emit(EngineState.Buffering)

            rig.engine.stall()
            rig.wait(3.seconds)

            assertEquals(Phase.Reconnecting, rig.state.phase)
        }
}
