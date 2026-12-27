package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import io.github.kemurixd.lurk.feature.player.EngineError
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.VideoCodec
import io.github.kemurixd.lurk.playback.Variant
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class Media3PlayerEngineTest {
    private fun error(code: Int) = PlaybackException("failed", null, code)

    private fun format(mime: String) = Format.Builder().setSampleMimeType(mime).build()

    @Test
    fun decoderErrorMapsToCodec() {
        val e = error(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)

        assertEquals(EngineError.Decoder(VideoCodec.HEVC), engineErrorOf(e, format(MimeTypes.VIDEO_H265)))
        assertEquals(EngineError.Decoder(VideoCodec.AV1), engineErrorOf(e, format(MimeTypes.VIDEO_AV1)))
        assertEquals(EngineError.Decoder(VideoCodec.H264), engineErrorOf(e, format(MimeTypes.VIDEO_H264)))
    }

    @Test
    fun decodingFailureMapsToCodecToo() {
        val e = error(PlaybackException.ERROR_CODE_DECODING_FAILED)

        assertEquals(EngineError.Decoder(VideoCodec.HEVC), engineErrorOf(e, format(MimeTypes.VIDEO_H265)))
    }

    @Test
    fun audioDecoderErrorIsNotACodecFallback() {
        val e = error(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)

        assertEquals(EngineError.Unknown, engineErrorOf(e, format(MimeTypes.AUDIO_AAC)))
        assertEquals(EngineError.Unknown, engineErrorOf(e, null))
    }

    @Test
    fun networkLoadErrorsAreNetworkErrors() {
        // UnknownHostException with the network off arrives as a connection failure.
        val network =
            listOf(
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            )
        for (code in network) assertEquals(EngineError.Network, engineErrorOf(error(code), null), "$code")
    }

    @Test
    fun contentErrorsAreSourceErrors() {
        val content =
            listOf(
                PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
                PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            )
        for (code in content) assertEquals(EngineError.Source, engineErrorOf(error(code), null), "$code")
    }

    @Test
    fun behindLiveWindowIsNotAFailure() {
        // The service seeks back to live and prepares again, so the engine only sees a rebuffer.
        val e = error(PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW)

        assertNull(engineErrorOf(e, null))
        assertEquals(EngineState.Buffering, engineStateOf(Player.STATE_IDLE, playWhenReady = true, e, null))
    }

    @Test
    fun playerStatesMapToEngineStates() {
        assertEquals(EngineState.Idle, engineStateOf(Player.STATE_IDLE, playWhenReady = false, null, null))
        assertEquals(EngineState.Buffering, engineStateOf(Player.STATE_BUFFERING, playWhenReady = true, null, null))
        assertEquals(EngineState.Playing, engineStateOf(Player.STATE_READY, playWhenReady = true, null, null))
        assertEquals(EngineState.Paused, engineStateOf(Player.STATE_READY, playWhenReady = false, null, null))
        assertEquals(EngineState.Ended, engineStateOf(Player.STATE_ENDED, playWhenReady = true, null, null))
        assertEquals(
            EngineState.Failed(EngineError.Decoder(VideoCodec.AV1)),
            engineStateOf(
                Player.STATE_IDLE,
                playWhenReady = true,
                error(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED),
                format(MimeTypes.VIDEO_AV1),
            ),
        )
    }

    @Test
    fun aPausedPlayerIsPausedWhileItStillLoads() {
        assertEquals(EngineState.Paused, engineStateOf(Player.STATE_BUFFERING, playWhenReady = false, null, null))

        val behind = error(PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW)
        assertEquals(EngineState.Paused, engineStateOf(Player.STATE_IDLE, playWhenReady = false, behind, null))
    }

    @Test
    fun aPlayerTheSystemHoldsBackIsPaused() {
        for (state in listOf(Player.STATE_BUFFERING, Player.STATE_READY)) {
            assertEquals(EngineState.Paused, engineStateOf(state, playWhenReady = true, null, null, suppressed = true))
        }
    }

    @Test
    fun audioOnlyDisablesTheVideoTrackType() {
        val params = trackParameters(TrackSelectionParameters.DEFAULT, pin = null, videoOff = true)

        assertTrue(C.TRACK_TYPE_VIDEO in params.disabledTrackTypes)
        assertFalse(
            C.TRACK_TYPE_VIDEO in trackParameters(params, pin = null, videoOff = false).disabledTrackTypes,
        )
    }

    @Test
    fun manualVariantPinsItsBitrateAndAutoClearsIt() {
        val variant = Variant("720p60", "https://cdn.example.net/720p60.m3u8?token=t", 3_422_999, 1280, 720, 60f)

        val pinned = trackParameters(TrackSelectionParameters.DEFAULT, pin = variant, videoOff = false)
        val auto = trackParameters(pinned, pin = null, videoOff = false)

        assertEquals(3_422_999, pinned.minVideoBitrate)
        assertEquals(3_422_999, pinned.maxVideoBitrate)
        assertEquals(TrackSelectionParameters.DEFAULT.minVideoBitrate, auto.minVideoBitrate)
        assertEquals(TrackSelectionParameters.DEFAULT.maxVideoBitrate, auto.maxVideoBitrate)
    }
}
