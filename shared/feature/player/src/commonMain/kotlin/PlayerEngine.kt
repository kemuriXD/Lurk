package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.LiveTuning
import io.github.kemurixd.lurk.playback.ResolvedStream
import io.github.kemurixd.lurk.playback.Variant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The one video player of the app, without any platform types. Each platform implements it over its own player.
 * [NowPlaying] is its only caller and calls it from `DispatcherProvider.main`.
 *
 * Every playlist request of a prepared stream must go through [ResolvedStream.session]; segments never do.
 */
interface PlayerEngine {
    /**
     * Loads [stream] and starts it with [start], playing unless [StartOptions.play] is off. Replaces whatever was
     * loaded. [state] is this stream's by the time this returns ([EngineState.Buffering], or [EngineState.Paused]
     * without [StartOptions.play]), so a state from the previous stream is never seen after it.
     * A newer stream cancels a prepare still in progress and then calls [stop]; a cancelled prepare must not load its
     * stream after that.
     */
    suspend fun prepare(
        stream: ResolvedStream,
        start: StartOptions,
    )

    fun play()

    fun pause()

    /** Jumps to the live edge; the live tuning then settles the player at its target. */
    fun seekToLive()

    /** `null` is Auto: adaptive over every video variant. */
    fun setVariant(variant: Variant?)

    fun setSpeed(speed: Float)

    /**
     * While on, only audio is fetched: the engine plays the master's audio-only variant playlist (still through the
     * session) when it has one, and otherwise (Kick) the lowest-bandwidth video variant above 360p, which keeps the
     * original audio, with the video track off. Switching re-loads the playlist, so the state passes through
     * Buffering, never Idle or Ended. Off returns to the master with the earlier variant choice.
     */
    fun setAudioOnly(on: Boolean)

    fun setLiveTuning(tuning: LiveTuning)

    /**
     * The delay this player settles at when it is asked for [target] and the stream comes in pieces of [segment], in
     * the terms of [PlaybackStats.latency]. One that can't come as near as it is asked to says so here. Otherwise every
     * stream would count as behind live.
     */
    fun nearestToLive(
        target: Duration,
        segment: Duration,
    ): Duration = target

    /** Stops and unloads. [state] goes back to [EngineState.Idle]. */
    fun stop()

    /**
     * [EngineState.Buffering] only while the player wants to play and can't yet: a stream that shows no picture for a
     * while is loaded again and then plays. A paused one is [EngineState.Paused], even while it still loads and also
     * when the system paused it (headphones unplugged), or that reload would start sound by itself.
     */
    val state: StateFlow<EngineState>

    /** One item per rebuffer after playback had started, but none for the wait after [seekToLive]. */
    val stalls: Flow<Unit>

    /** The program date-time on screen, as it advances. */
    val playhead: Flow<Instant>

    /**
     * What the stats line shows. No URLs or hosts. Null while nothing plays. A stream's segment length comes as soon as
     * its playlist has been read, before its first picture, with the latency if the player knows it by then.
     */
    val stats: StateFlow<PlaybackStats?>

    /** The playback service asks for playback to stop: the notification was closed or the task removed. */
    val stopRequests: Flow<Unit>
}

/**
 * How [PlayerEngine.prepare] starts a stream. [variant] null is Auto; [media] is what the media controls show. Without
 * [play] the stream is prepared paused, and plays once [PlayerEngine.play] is called.
 */
data class StartOptions(
    val variant: Variant?,
    val audioOnly: Boolean,
    val speed: Float,
    val tuning: LiveTuning,
    val profile: BufferProfile,
    val media: MediaInfo,
    val play: Boolean = true,
)

/**
 * What the notification, lock screen and Bluetooth devices show for the stream: the channel's name as the [title], the
 * stream's title (or its category) as the [subtitle] and a public image as the [artworkUrl]. Other apps read all of it,
 * so it never holds a playlist URL. Empty text rather than null, so no screen reads "null".
 */
data class MediaInfo(
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
)

sealed interface EngineState {
    data object Idle : EngineState

    data object Buffering : EngineState

    data object Playing : EngineState

    data object Paused : EngineState

    data object Ended : EngineState

    data class Failed(
        val error: EngineError,
    ) : EngineState
}

sealed interface EngineError {
    /** The decoder for [codec] failed on this device. */
    data class Decoder(
        val codec: VideoCodec,
    ) : EngineError

    /**
     * Loading stopped over the network (no connection, a timeout, an HTTP error) after the player's own retries. It
     * can come back by itself.
     */
    data object Network : EngineError

    /** The stream can't be played as loaded (a malformed playlist or segment): trying again won't help. */
    data object Source : EngineError

    data object Unknown : EngineError
}

enum class VideoCodec { AV1, HEVC, H264 }

/** Host-free playback numbers for the stats line. */
data class PlaybackStats(
    val width: Int?,
    val height: Int?,
    val frameRate: Float?,
    val codec: VideoCodec?,
    val bitrate: Long?,
    val bufferAhead: Duration,
    val latency: Duration?,
    val droppedFrames: Int,
    /** The typical segment length of the playlist being played; null until one has loaded. Not shown. */
    val segment: Duration? = null,
)
