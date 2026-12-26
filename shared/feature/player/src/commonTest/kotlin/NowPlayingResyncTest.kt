package io.github.kemurixd.lurk.feature.player

import app.cash.turbine.test
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import io.github.kemurixd.lurk.feature.testing.testStream
import io.github.kemurixd.lurk.playback.PlaybackGrant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Coming back to a stream after being away brings it to live, and plays it only when the viewer asked. */
@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingResyncTest {
    @Test
    fun resyncSeeksToLiveWhenBehind() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.stats.value = stats(latency = 7.5.seconds)

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(1, rig.engine.seekToLiveCalls)
        }

    @Test
    fun resyncNoopAtLive() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()

            rig.engine.stats.value = stats(latency = 6.seconds)
            rig.nowPlaying.resync()
            runCurrent()
            // Exactly one segment past the 5 s target is still at live.
            rig.engine.stats.value = stats(latency = 7.seconds)
            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(0, rig.engine.seekToLiveCalls)
            assertEquals(1, rig.source.calls)
        }

    @Test
    fun resyncWithoutLiveTargetUsesThePolicyTarget() =
        runTest {
            val kick = FakePlaybackSource(Platform.KICK)
            kick.next = { Outcome.Success(PlaybackGrant(FakePlaybackSource.MASTER)) }
            val rig = PlayerRig(this, source = kick)
            rig.open(testStream(Platform.KICK))

            rig.engine.stats.value = stats(latency = 6.seconds)
            rig.nowPlaying.resync()
            runCurrent()
            assertEquals(0, rig.engine.seekToLiveCalls)

            rig.engine.stats.value = stats(latency = 8.seconds)
            rig.nowPlaying.resync()
            runCurrent()
            assertEquals(1, rig.engine.seekToLiveCalls)
        }

    @Test
    fun expandingAPausedMiniSeeksToLiveAndPlays() =
        runTest {
            // Mini paused for 40 s, then tapped: the stale buffer must not play.
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.emit(EngineState.Paused)
            runCurrent()
            rig.engine.stats.value = stats(latency = 45.seconds)

            rig.nowPlaying.resync(play = true)
            runCurrent()

            assertEquals(1, rig.engine.seekToLiveCalls)
            assertEquals(1, rig.engine.playCalls)
        }

    @Test
    fun foregroundReturnSeeksToLiveButStaysPaused() =
        runTest {
            // The pause may have been the system's (headphones out, focus lost): a return never starts audio.
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.emit(EngineState.Paused)
            runCurrent()
            rig.engine.stats.value = stats(latency = 45.seconds)

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(1, rig.engine.seekToLiveCalls)
            assertEquals(0, rig.engine.playCalls)
        }

    @Test
    fun resyncWhilePausedWithoutALatencySeeksToLive() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.engine.emit(EngineState.Paused)
            runCurrent()

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(1, rig.engine.seekToLiveCalls)
            assertEquals(0, rig.engine.playCalls)
        }

    @Test
    fun expandingAPausedMiniAtLiveOnlyPlays() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.loadMedia()
            rig.engine.emit(EngineState.Paused)
            runCurrent()
            rig.engine.stats.value = stats(latency = 6.seconds)

            rig.nowPlaying.resync(play = true)
            runCurrent()

            assertEquals(0, rig.engine.seekToLiveCalls)
            assertEquals(1, rig.engine.playCalls)
        }

    @Test
    fun resyncAfterEndedReResolves() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.engine.emit(EngineState.Ended)
            runCurrent()
            rig.nowPlaying.setHost(PlayerHostState.Mini)

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(2, rig.source.calls)
            assertEquals(2, rig.engine.prepared.size)
            assertEquals(Phase.Buffering, rig.state.phase)
            assertEquals(PlayerHostState.Mini, rig.state.host)
        }
}
