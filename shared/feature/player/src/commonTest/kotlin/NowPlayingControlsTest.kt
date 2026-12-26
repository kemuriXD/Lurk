package io.github.kemurixd.lurk.feature.player

import app.cash.turbine.test
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.common.isRetryable
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.storage.BufferProfileSetting
import io.github.kemurixd.lurk.core.storage.QualitySetting
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.AD_AT_EDGE
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.AD_BEHIND
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.MEDIA
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.OTHER
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.SEGMENT_START
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.STREAM
import io.github.kemurixd.lurk.feature.player.PlayerRig.Companion.WEAVER
import io.github.kemurixd.lurk.feature.testing.FakePlaybackSource
import io.github.kemurixd.lurk.feature.testing.testStream
import io.github.kemurixd.lurk.playback.AdState
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.PlaybackGrant
import io.github.kemurixd.lurk.playback.ProxyEndpoint
import io.github.kemurixd.lurk.playback.ProxyMode
import io.github.kemurixd.lurk.playback.ProxySettings
import io.github.kemurixd.lurk.playback.ProxyStatus
import io.github.kemurixd.lurk.playback.RollType
import io.github.kemurixd.lurk.playback.TokenFlags
import io.github.kemurixd.lurk.playback.Variant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Engine failures, codec fallback and the controls of [NowPlaying]. */
@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingControlsTest {
    @Test
    fun hevcDecoderFailureReResolvesWithoutHevc() =
        runTest {
            val rig = PlayerRig(this, codecs = CodecSupport(av1 = true, hevc = true))
            val phases = rig.recordPhases()
            rig.open()
            rig.engine.emit(EngineState.Playing)
            runCurrent()

            rig.engine.emit(EngineState.Failed(EngineError.Decoder(VideoCodec.HEVC)))
            runCurrent()

            assertEquals(
                listOf(CodecSupport(av1 = true, hevc = true), CodecSupport(av1 = true, hevc = false)),
                rig.source.codecsSeen,
            )
            assertEquals(2, rig.engine.prepared.size)
            assertTrue(phases.none { it is Phase.Failed }, "phases: $phases")
            assertEquals(Phase.Buffering, rig.state.phase)
        }

    @Test
    fun brokenCodecStaysOffForLaterOpens() =
        runTest {
            val rig = PlayerRig(this, codecs = CodecSupport(av1 = true, hevc = true))
            rig.open()
            rig.engine.emit(EngineState.Failed(EngineError.Decoder(VideoCodec.AV1)))
            runCurrent()

            rig.open(OTHER)

            assertEquals(CodecSupport(av1 = false, hevc = true), rig.source.codecsSeen.last())
        }

    @Test
    fun h264DecoderFailureFailsWithRetry() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()

            rig.engine.emit(EngineState.Failed(EngineError.Decoder(VideoCodec.H264)))
            runCurrent()

            // H.264 is the last codec, so there is no fallback; but a decoder can fail once and work again, so the
            // failure is a retryable one, not "not supported".
            val failed = assertIs<Phase.Failed>(rig.state.phase)
            assertEquals(Phase.Failed(LurkError.Unexpected, decoder = true), failed)
            assertTrue(failed.error.isRetryable)
            assertEquals(1, rig.source.calls)

            rig.nowPlaying.reload()
            runCurrent()

            assertEquals(2, rig.source.calls)
            assertEquals(2, rig.engine.prepared.size)
            assertEquals(CodecSupport.H264_ONLY, rig.source.codecsSeen.last())
        }

    @Test
    fun sourceFailureFails() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()

            rig.engine.emit(EngineState.Failed(EngineError.Source))
            runCurrent()

            assertEquals(Phase.Failed(LurkError.Unexpected), rig.state.phase)
            assertEquals(1, rig.source.calls)
        }

    @Test
    fun controlsAfterEndOrFailureDoNotReachTheEngine() =
        runTest {
            for (end in listOf(EngineState.Ended, EngineState.Failed(EngineError.Source))) {
                val rig = PlayerRig(this)
                rig.open()
                rig.loadMedia()
                val variant = rig.state.variants.first { it.height == 720 }
                rig.engine.emit(end)
                runCurrent()
                val tunings = rig.engine.liveTunings.size

                rig.nowPlaying.play()
                rig.nowPlaying.pause()
                rig.nowPlaying.selectVariant(variant)
                rig.nowPlaying.setSpeed(1.5f)
                rig.nowPlaying.setAudioOnly(true)
                rig.nowPlaying.setLowLatency(false)
                runCurrent()

                assertEquals(0, rig.engine.playCalls, "$end")
                assertEquals(0, rig.engine.pauseCalls, "$end")
                assertTrue(rig.engine.variants.isEmpty(), "$end")
                assertTrue(rig.engine.speeds.isEmpty(), "$end")
                assertTrue(rig.engine.audioOnly.isEmpty(), "$end")
                assertEquals(tunings, rig.engine.liveTunings.size, "$end")
            }
        }

    @Test
    fun reloadDuringTheFirstPrepareWaitsForIt() =
        runTest {
            val rig = PlayerRig(this)
            val firstPrepare = CompletableDeferred<Unit>()
            rig.engine.onPrepare = { call -> if (call == 0) firstPrepare.await() }
            rig.open()
            rig.status = { url -> if (url.startsWith(WEAVER)) 403 else null }

            // The engine's first playlist load gets a 403 while its prepare is still running.
            rig.loadMedia()
            assertEquals(1, rig.engine.prepared.size)

            firstPrepare.complete(Unit)
            runCurrent()

            assertEquals(2, rig.engine.prepared.size)
            assertEquals(FakePlaybackSource.MASTER_2, rig.engine.current.masterUrl)
            assertEquals(1, rig.engine.mostConcurrentPrepares)
        }

    @Test
    fun codecFallbackKeepsTheViewersChoices() =
        runTest {
            val rig = PlayerRig(this, codecs = CodecSupport(av1 = false, hevc = true))
            rig.open()
            val v720 = rig.state.variants.first { it.height == 720 }
            rig.nowPlaying.selectVariant(v720)
            rig.nowPlaying.setSpeed(1.5f)
            rig.nowPlaying.setAudioOnly(true)
            rig.nowPlaying.setLowLatency(false)
            runCurrent()

            rig.engine.emit(EngineState.Failed(EngineError.Decoder(VideoCodec.HEVC)))
            runCurrent()

            val start =
                rig.engine.prepared
                    .last()
                    .start
            assertEquals(2, rig.engine.prepared.size)
            assertEquals(720, start.variant?.height)
            assertEquals(1.5f, start.speed)
            assertTrue(start.audioOnly)
            assertNull(start.tuning.targetOffset)
            assertEquals(1f, start.tuning.maxSpeed)
            assertEquals(720, rig.state.variant?.height)
            assertEquals(1.5f, rig.state.speed)
            assertTrue(rig.state.audioOnly)
            assertFalse(rig.state.lowLatency)
        }

    @Test
    fun reloadKeepsTheViewersChoices() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            val v720 = rig.state.variants.first { it.height == 720 }
            rig.nowPlaying.selectVariant(v720)
            rig.nowPlaying.setSpeed(1.5f)
            rig.nowPlaying.setAudioOnly(true)
            rig.nowPlaying.setLowLatency(false)
            runCurrent()

            rig.nowPlaying.reload()
            runCurrent()

            val start =
                rig.engine.prepared
                    .last()
                    .start
            assertEquals(2, rig.engine.prepared.size)
            assertEquals(720, start.variant?.height)
            assertEquals(1.5f, start.speed)
            assertTrue(start.audioOnly)
            assertNull(start.tuning.targetOffset)
            assertEquals(720, rig.state.variant?.height)
            assertEquals(1.5f, rig.state.speed)
            assertTrue(rig.state.audioOnly)
            assertFalse(rig.state.lowLatency)
        }

    @Test
    fun statsFollowTheEngine() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            assertNull(rig.nowPlaying.stats.value)

            rig.engine.stats.value = stats(latency = 3.seconds)

            assertEquals(stats(latency = 3.seconds), rig.nowPlaying.stats.value)
        }

    @Test
    fun codecFallbackKeepsAuto() =
        runTest {
            val rig = PlayerRig(this, codecs = CodecSupport(av1 = false, hevc = true))
            rig.settings { it.copy(qualityWifi = QualitySetting.P480) }
            rig.open()
            rig.nowPlaying.selectVariant(null)
            runCurrent()

            rig.engine.emit(EngineState.Failed(EngineError.Decoder(VideoCodec.HEVC)))
            runCurrent()

            assertNull(
                rig.engine.prepared
                    .last()
                    .start.variant,
            )
            assertNull(rig.state.variant)
        }

    @Test
    fun playerStateCarriesNoPlaylistUrl() =
        runTest {
            val rig = PlayerRig(this)
            rig.settings { it.copy(qualityWifi = QualitySetting.P720) }
            rig.open()

            val texts =
                listOf(
                    rig.state.toString(),
                    rig.engine.prepared
                        .single()
                        .start
                        .toString(),
                )
            for (text in texts) {
                // Variant.toString keeps the playlist's host (video-weaver) by design; never its path or query.
                listOf("/v1/playlist/", "token=", "sig=", "?").forEach { assertFalse(it in text, "$it leaked: $text") }
            }
            assertEquals(720, rig.state.variant?.height)
        }

    @Test
    fun controlsReachTheEngine() =
        runTest {
            val rig = PlayerRig(this)
            rig.open()
            val v720 = rig.state.variants.first { it.height == 720 }

            rig.nowPlaying.pause()
            rig.nowPlaying.play()
            rig.nowPlaying.selectVariant(v720)
            rig.nowPlaying.setSpeed(1.5f)
            rig.nowPlaying.setAudioOnly(true)
            rig.nowPlaying.setHost(PlayerHostState.Mini)
            runCurrent()

            assertEquals(1, rig.engine.pauseCalls)
            assertEquals(1, rig.engine.playCalls)
            assertEquals(listOf<Variant?>(v720), rig.engine.variants)
            assertEquals(listOf(1.5f), rig.engine.speeds)
            assertEquals(listOf(true), rig.engine.audioOnly)
            assertEquals(v720, rig.state.variant)
            assertEquals(1.5f, rig.state.speed)
            assertTrue(rig.state.audioOnly)
            assertEquals(PlayerHostState.Mini, rig.state.host)
        }
}
