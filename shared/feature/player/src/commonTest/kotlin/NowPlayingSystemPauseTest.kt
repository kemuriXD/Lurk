package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.playback.CodecSupport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * A pause that doesn't come through [NowPlaying.pause] (headphones unplugged, audio focus lost for good, a refused
 * foreground start, the notification's own Pause) reaches it only as the engine's [EngineState.Paused]. It is still
 * the end of the viewer's play intent: nothing afterwards (a reconnect, a decoder fallback) may start audio again by
 * itself. A transient interruption (a call, a navigation prompt) keeps the engine playing, so it resumes as before.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingSystemPauseTest {
    private fun TestScope.playing(codecs: CodecSupport = CodecSupport.H264_ONLY): PlayerRig {
        val rig = PlayerRig(this, codecs)
        rig.open()
        rig.engine.emit(EngineState.Playing)
        runCurrent()
        return rig
    }

    @Test
    fun aReconnectAfterASystemPauseComesBackPaused() =
        runTest {
            val rig = playing()
            rig.engine.emit(EngineState.Paused)
            runCurrent()

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(2.seconds)

            assertEquals(2, rig.engine.prepared.size)
            assertFalse(
                rig.engine.prepared
                    .last()
                    .start.play,
                "the reconnect started audio after a system pause",
            )
            assertEquals(0, rig.engine.playCalls)
        }

    @Test
    fun aDecoderFallbackAfterASystemPauseComesBackPaused() =
        runTest {
            val rig = playing(CodecSupport(av1 = true, hevc = true))
            rig.engine.emit(EngineState.Paused)
            runCurrent()

            rig.engine.emit(EngineState.Failed(EngineError.Decoder(VideoCodec.AV1)))
            runCurrent()

            assertEquals(2, rig.engine.prepared.size)
            assertFalse(
                rig.engine.prepared
                    .last()
                    .start.play,
                "the fallback started audio after a system pause",
            )
        }

    @Test
    fun theViewersPlayAfterASystemPauseCountsAgain() =
        runTest {
            val rig = playing()
            rig.engine.emit(EngineState.Paused)
            runCurrent()

            rig.nowPlaying.play()
            runCurrent()
            rig.engine.emit(EngineState.Playing)
            runCurrent()
            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(2.seconds)

            assertTrue(
                rig.engine.prepared
                    .last()
                    .start.play,
            )
        }

    @Test
    fun aTransientInterruptionStillResumes() =
        runTest {
            // A short focus loss keeps the engine playing (Media3 only suppresses the output), and a rebuffer is no
            // pause: a reconnect after either plays again.
            val rig = playing()
            rig.engine.emit(EngineState.Buffering)
            runCurrent()
            rig.engine.emit(EngineState.Playing)
            runCurrent()

            rig.engine.emit(EngineState.Failed(EngineError.Network))
            runCurrent()
            advanceTimeBy(2.seconds)

            assertEquals(2, rig.engine.prepared.size)
            assertTrue(
                rig.engine.prepared
                    .last()
                    .start.play,
                "a reconnect after an interruption stayed paused",
            )
        }
}
