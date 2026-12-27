package io.github.kemurixd.lurk.android.common.app.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import io.github.kemurixd.lurk.feature.player.EngineError
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.VideoCodec
import io.github.kemurixd.lurk.playback.QualityPreference
import io.github.kemurixd.lurk.playback.QualitySelector
import io.github.kemurixd.lurk.playback.Variant

private val DECODER_ERRORS =
    setOf(
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    )

/**
 * Input/output failures that can pass by themselves: no connection (an unknown host while offline lands here), a
 * timeout, an HTTP error or an unclassified IO failure. `NowPlaying` reconnects after these.
 */
private val NETWORK_ERRORS =
    setOf(
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    )

/** Media3 groups its error codes by the thousand: 2xxx input/output, 3xxx parsing. The rest of those won't pass. */
private val SOURCE_ERRORS = 2000..3999

/**
 * The engine error for a player [error]. [format] is the format of the renderer that failed, when the service saw
 * one: a decoder error on a video format names its codec, so `NowPlaying` can fall back to H.264. Null for
 * [PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW], which [PlaybackService] recovers from by itself.
 */
internal fun engineErrorOf(
    error: PlaybackException,
    format: Format?,
): EngineError? =
    when (error.errorCode) {
        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> null
        in DECODER_ERRORS -> decoderError(format)
        in NETWORK_ERRORS -> EngineError.Network
        in SOURCE_ERRORS -> EngineError.Source
        else -> EngineError.Unknown
    }

/** A video decoder failure names its codec; anything else (an audio decoder, an unknown format) can't fall back. */
private fun decoderError(format: Format?): EngineError =
    format?.sampleMimeType?.let(::videoCodecOf)?.let(EngineError::Decoder) ?: EngineError.Unknown

/** The codec a video MIME type names, or null for anything else. */
internal fun videoCodecOf(mime: String): VideoCodec? =
    when (mime) {
        MimeTypes.VIDEO_H264 -> VideoCodec.H264
        MimeTypes.VIDEO_H265 -> VideoCodec.HEVC
        MimeTypes.VIDEO_AV1 -> VideoCodec.AV1
        else -> null
    }

/**
 * The engine state for a player's [playbackState], [playWhenReady] and [error]; see [engineErrorOf]. A player that is
 * not to play is paused even while it still loads, and so is one the system keeps [suppressed] (another app has the
 * sound). Waiting for data is only what a player that wants to play does.
 */
internal fun engineStateOf(
    playbackState: Int,
    playWhenReady: Boolean,
    error: PlaybackException?,
    failedFormat: Format?,
    suppressed: Boolean = false,
): EngineState {
    val waiting = waitingState(playWhenReady && !suppressed)
    if (error != null) return engineErrorOf(error, failedFormat)?.let(EngineState::Failed) ?: waiting
    return when (playbackState) {
        Player.STATE_BUFFERING -> waiting
        Player.STATE_READY -> if (playWhenReady && !suppressed) EngineState.Playing else EngineState.Paused
        Player.STATE_ENDED -> EngineState.Ended
        else -> EngineState.Idle
    }
}

/** The state of a stream that has nothing to show yet. */
internal fun waitingState(plays: Boolean): EngineState = if (plays) EngineState.Buffering else EngineState.Paused

/** What the player loads: [url] as its media item, the video bitrate [pin] (null: adaptive) and the video track. */
internal data class PlaybackPlan(
    val url: String,
    val pin: Variant?,
    val videoOff: Boolean,
) {
    override fun toString(): String = "PlaybackPlan(pin=$pin, videoOff=$videoOff)"
}

/**
 * What to load for the viewer's choices.
 * - Video: the master, pinned to [variant] (null: Auto).
 * - Audio-only, while the variant URLs are current: one variant's media playlist as the media item, with video off.
 *   [QualitySelector] picks it: the audio-only variant when the master has one, and otherwise (Kick) a video one.
 *   Media3's HLS drops audio-only variants when video ones exist, and with the video track type off its variant
 *   choice stays wherever it was, so a pin on the master would not hold. It stays a playlist load, so it still goes
 *   through the session.
 * - Audio-only after a reload ([variantsCurrent] false: the variants and their signed URLs are from the first master):
 *   the master, pinned to the video variant [QualitySelector] picks for listening. The video track stays on,
 *   since the pin only holds while video is selected; the pinned variant is what gets fetched.
 *
 * An audio-only [variant] counts as audio-only.
 */
internal fun playbackPlan(
    masterUrl: String,
    variants: List<Variant>,
    variant: Variant?,
    audioOnly: Boolean,
    variantsCurrent: Boolean,
): PlaybackPlan {
    val listen = listenVariant(variants)
    return when {
        !audioOnly && variant?.audioOnly != true -> {
            PlaybackPlan(masterUrl, variant, videoOff = false)
        }

        listen != null && variantsCurrent -> {
            PlaybackPlan(listen.url, pin = null, videoOff = true)
        }

        else -> {
            PlaybackPlan(
                masterUrl,
                listenVariant(variants.filterNot { it.audioOnly }),
                videoOff = false,
            )
        }
    }
}

private fun listenVariant(variants: List<Variant>): Variant? =
    QualitySelector.initial(variants, QualityPreference.AudioOnly)

/**
 * [base] with the video track type off when [videoOff], and the video bitrate pinned to [pin]'s. HLS gives each
 * variant's format its `BANDWIDTH` as bitrate, so the pin selects exactly that variant; null (Auto) lifts it so the
 * player adapts again.
 */
internal fun trackParameters(
    base: TrackSelectionParameters,
    pin: Variant?,
    videoOff: Boolean,
): TrackSelectionParameters {
    val builder = base.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, videoOff)
    val bitrate = pin?.bandwidth?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt()
    if (bitrate == null) {
        builder
            .setMinVideoBitrate(TrackSelectionParameters.DEFAULT.minVideoBitrate)
            .setMaxVideoBitrate(TrackSelectionParameters.DEFAULT.maxVideoBitrate)
    } else {
        builder.setMinVideoBitrate(bitrate).setMaxVideoBitrate(bitrate)
    }
    return builder.build()
}
