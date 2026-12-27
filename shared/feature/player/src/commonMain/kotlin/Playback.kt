package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.LiveTuning
import io.github.kemurixd.lurk.playback.LowLatencyPolicy
import io.github.kemurixd.lurk.playback.ResolvedStream
import io.github.kemurixd.lurk.playback.StallBackoff
import io.github.kemurixd.lurk.playback.Variant
import io.github.kemurixd.lurk.playback.liveTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** What the viewer picked for a stream; [variant] null is Auto. */
internal data class Choices(
    val variant: Variant?,
    val speed: Float,
    val audioOnly: Boolean,
    val lowLatency: Boolean,
)

/** One open of [NowPlaying]: its job, the session once resolved, and the inputs of its live target. */
internal class Playback(
    val stream: Stream,
    val keep: Choices?,
    val job: Job,
    val scope: CoroutineScope,
    private val timeSource: TimeSource.WithComparableMarks,
) {
    val backoff = StallBackoff(timeSource)
    var resolved: ResolvedStream? = null
    var profile = BufferProfile.BALANCED
    var catchUpCap = LowLatencyPolicy.MAX_SPEED
    var segment: Duration? = null
    var applied: LiveTuning? = null

    /** When this playback first showed a picture. */
    private var firstPicture: TimeMark? = null
    val hasPlayed: Boolean get() = firstPicture != null

    /** Played since the viewer opened it, counting the playbacks before a reconnect. */
    var watched = false

    /**
     * Off for a stream opened paused or paused since (by the viewer or the system), until the viewer plays it. It
     * still counts once this playback is [closed]: the reconnect that follows reads it when it starts.
     */
    var play = true

    /** The engine has said it is paused, so when it plays next, somebody asked it to. */
    var enginePaused = false

    /** Started by a reconnect, and not played since. */
    var reconnecting = false

    /**
     * It goes to another place in the stream, after a jump to live or a pause, and has to load that first. A wait for
     * it is not an interruption, unless the engine reports a stall as well.
     */
    var moving = false

    /** What the engine's stats were when it had just been given this stream; null once there are others. */
    var oldStats: PlaybackStats? = null

    /** Turns a rebuffer that lasts into [Phase.Reconnecting]; cancelled by the next engine state. */
    var rebuffer: Job? = null
    var stepDown: Job? = null

    /** Loads the stream again when no picture comes; see [NowPlaying]. */
    var stuck: Job? = null
    var closed = false

    /** Held around every [PlayerEngine.prepare] of this playback. */
    val preparing = Mutex()

    fun onPicture() {
        if (firstPicture == null) firstPicture = timeSource.markNow()
    }

    /** Whether this playback had a picture at least [time] ago. */
    fun hasPlayedFor(time: Duration): Boolean = firstPicture?.let { it.elapsedNow() >= time } == true

    /** How the engine starts this playback's stream: the given choices with its buffer profile and media info. */
    fun startOptions(
        variant: Variant?,
        audioOnly: Boolean,
        speed: Float,
        tuning: LiveTuning,
        play: Boolean,
    ) = StartOptions(variant, audioOnly, speed, tuning, profile, mediaInfoOf(stream), play)

    /**
     * The policy's tuning for the segment length, capped at the catch-up setting, shifted by profile and back-off.
     * Before a Twitch stream's first media playlist its segments are taken to be [TWITCH_SEGMENT], so the media item
     * carries a target from the start; Kick waits for the engine to report its segments.
     */
    fun tuningFor(
        resolved: ResolvedStream,
        lowLatency: Boolean,
    ): LiveTuning {
        val on = lowLatency && resolved.lowLatencyCapable
        val segment = segment ?: TWITCH_SEGMENT.takeIf { stream.channel.platform == Platform.TWITCH }
        val base = LowLatencyPolicy.tuning(on, capable = true, segment = segment)
        val capped = if (on) base.copy(minSpeed = LowLatencyPolicy.MIN_SPEED, maxSpeed = catchUpCap) else base
        return liveTarget(capped, profile, backoff.extraSegments(), segment)
    }

    /**
     * Whether [latency] is more than one segment behind where the player settles for the live target, which [nearest]
     * tells (see [PlayerEngine.nearestToLive]). Without a target (low latency off, or Kick) the policy's target stands
     * in, and without a known segment length a typical one.
     */
    fun isBehindLive(
        latency: Duration?,
        nearest: (target: Duration, segment: Duration) -> Duration,
    ): Boolean {
        val segment = segment ?: TYPICAL_SEGMENT
        val target =
            applied?.targetOffset
                ?: LowLatencyPolicy.tuning(lowLatencyOn = true, capable = true, segment = segment).targetOffset
        return resolved != null && latency != null && target != null && latency > nearest(target, segment) + segment
    }

    private companion object {
        /** Twitch cuts 2 s segments while its playlists declare a 6 s target duration. */
        val TWITCH_SEGMENT = 2.seconds

        /** For a stream whose segments are not known (Kick): Twitch's length. */
        val TYPICAL_SEGMENT = 2.seconds
    }
}

/** The variant with [v]'s height (and frame rate, when one matches), or null when there is none. */
internal fun List<Variant>.like(v: Variant): Variant? {
    val same = filter { it.audioOnly == v.audioOnly && it.height == v.height }
    return same.firstOrNull { it.frameRate == v.frameRate } ?: same.firstOrNull()
}

/** Null when [codec] is already off, or is H.264, which has nothing to fall back to. */
internal fun CodecSupport.without(codec: VideoCodec): CodecSupport? =
    when (codec) {
        VideoCodec.AV1 -> if (av1) copy(av1 = false) else null
        VideoCodec.HEVC -> if (hevc) copy(hevc = false) else null
        VideoCodec.H264 -> null
    }

internal fun EngineError.toLurkError(): LurkError =
    when (this) {
        EngineError.Network -> LurkError.Offline
        is EngineError.Decoder, EngineError.Source, EngineError.Unknown -> LurkError.Unexpected
    }

/**
 * The media controls' text for [stream]: the display name (the login when a restored page has none), and the title or
 * else the category. The avatar is the artwork, else the stream's thumbnail.
 */
internal fun mediaInfoOf(stream: Stream): MediaInfo =
    MediaInfo(
        title = stream.displayName.ifBlank { stream.channel.login },
        subtitle = stream.title.ifBlank { stream.category?.name.orEmpty() }.trim(),
        artworkUrl = stream.avatarUrl ?: stream.thumbnailUrl,
    )
