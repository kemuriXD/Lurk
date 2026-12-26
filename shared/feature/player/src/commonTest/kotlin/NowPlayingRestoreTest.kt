package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.STREAM
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.WEAVER
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** Opening a stream paused: what a page restored after process death does. */
@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingRestoreTest {
    @Test
    fun openPlaysByDefault() =
        runTest {
            val rig = PlayerRig(this)

            rig.open()

            assertTrue(
                rig.engine.prepared
                    .single()
                    .start.play,
            )
        }

    @Test
    fun aRestoredOpenIsPreparedPausedUntilPlay() =
        runTest {
            // After process death the page reopens its stream, but never starts audio by itself.
            val rig = PlayerRig(this)

            rig.nowPlaying.open(STREAM, play = false)
            runCurrent()

            assertFalse(
                rig.engine.prepared
                    .single()
                    .start.play,
            )
            rig.engine.emit(EngineState.Paused)
            runCurrent()
            assertEquals(Phase.Paused, rig.state.phase)
            assertEquals(0, rig.engine.playCalls)

            rig.nowPlaying.play()
            runCurrent()
            assertEquals(1, rig.engine.playCalls)
        }

    @Test
    fun aRestoredOpenStaysPausedThroughAReprepare() =
        runTest {
            val rig = PlayerRig(this)
            rig.nowPlaying.open(STREAM, play = false)
            runCurrent()
            rig.status = { url -> if (url.startsWith(WEAVER)) 403 else null }

            rig.loadMedia()

            val (_, second) = rig.engine.prepared
            assertFalse(second.start.play)
        }

    @Test
    fun aRestoredStreamThatFailsStaysPausedWhenTheAppReturns() =
        runTest {
            // The return to the app resolves a failed stream again, but must not start audio by itself.
            val rig = PlayerRig(this)
            rig.nowPlaying.open(STREAM, play = false)
            runCurrent()
            rig.engine.emit(EngineState.Failed(EngineError.Source))
            runCurrent()
            assertTrue(rig.state.phase is Phase.Failed)

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(2, rig.engine.prepared.size)
            assertFalse(
                rig.engine.prepared
                    .last()
                    .start.play,
                "the return started the stream",
            )
        }

    @Test
    fun aRestoredStreamThatEndedStaysPausedWhenTheAppReturns() =
        runTest {
            val rig = PlayerRig(this)
            rig.nowPlaying.open(STREAM, play = false)
            runCurrent()
            rig.engine.emit(EngineState.Ended)
            runCurrent()

            rig.nowPlaying.resync()
            runCurrent()

            assertFalse(
                rig.engine.prepared
                    .last()
                    .start.play,
                "the return started the stream",
            )
        }

    @Test
    fun theViewersPauseCarriesThroughAReconnect() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.engine.emit(EngineState.Playing)
            runCurrent()
            rig.nowPlaying.pause()
            rig.engine.emit(EngineState.Paused)
            runCurrent()

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(5.minutes)
            runCurrent()

            assertEquals(2, rig.engine.prepared.size)
            assertFalse(
                rig.engine.prepared
                    .last()
                    .start.play,
                "the reconnect undid the viewer's pause",
            )
        }

    @Test
    fun aPlayAfterThePauseCarriesThroughAReconnect() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.nowPlaying.pause()
            rig.nowPlaying.play()
            rig.engine.emit(EngineState.Playing)
            runCurrent()

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(5.minutes)
            runCurrent()

            assertTrue(
                rig.engine.prepared
                    .last()
                    .start.play,
            )
        }

    @Test
    fun aStreamThatFailedWhilePlayingStaysPausedWhenTheAppReturns() =
        runTest {
            // A return to the app resolves a failed stream again but never starts audio by itself.
            val rig = PlayerRig(this)
            rig.open()
            rig.engine.emit(EngineState.Playing)
            runCurrent()
            rig.engine.emit(EngineState.Failed(EngineError.Source))
            runCurrent()

            rig.nowPlaying.resync()
            runCurrent()

            assertEquals(2, rig.engine.prepared.size)
            assertFalse(
                rig.engine.prepared
                    .last()
                    .start.play,
                "the return started the stream",
            )
        }

    @Test
    fun expandingAStreamThatEndedWhilePlayingPlaysItAgain() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            rig.engine.emit(EngineState.Playing)
            runCurrent()
            rig.engine.emit(EngineState.Ended)
            runCurrent()

            rig.nowPlaying.resync(play = true)
            runCurrent()

            assertTrue(
                rig.engine.prepared
                    .last()
                    .start.play,
                "expanding did not play the stream",
            )
        }
}
