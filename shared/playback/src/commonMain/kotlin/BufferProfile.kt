package io.github.kemurixd.lurk.playback

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val DEFAULT_BUFFER = 50.seconds
private val PLAYBACK_BUFFER = 1.seconds
private val REBUFFER_BUFFER = 2.seconds

/**
 * How far behind live the player sits and how much it buffers. [offsetSegments] moves the live target by
 * whole segments (see [liveTarget]); the durations are the load-control numbers for the player.
 *
 * Balanced starts at Media3 1.11's `DefaultLoadControl` defaults. Stable doubles the min and max buffer,
 * Low latency halves them; the start thresholds stay the same for every profile. First values; they get
 * tuned on a real device.
 */
enum class BufferProfile(
    val offsetSegments: Int,
    val minBuffer: Duration,
    val maxBuffer: Duration,
    val playbackBuffer: Duration = PLAYBACK_BUFFER,
    val rebufferBuffer: Duration = REBUFFER_BUFFER,
) {
    STABLE(offsetSegments = 2, minBuffer = DEFAULT_BUFFER * 2, maxBuffer = DEFAULT_BUFFER * 2),
    BALANCED(offsetSegments = 0, minBuffer = DEFAULT_BUFFER, maxBuffer = DEFAULT_BUFFER),
    LOW_LATENCY(offsetSegments = -1, minBuffer = DEFAULT_BUFFER / 2, maxBuffer = DEFAULT_BUFFER / 2),
}
