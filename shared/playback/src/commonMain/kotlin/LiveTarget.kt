package io.github.kemurixd.lurk.playback

import kotlin.time.Duration

/**
 * Shifts [base]'s target by the profile offset plus [extraSegments] whole segments, kept within
 * [LiveTuning.minOffset] and [LiveTuning.maxOffset]. Returns [base] unchanged when it has no target
 * (low latency off, Kick, or no segment yet) or [segment] is unknown.
 */
fun liveTarget(
    base: LiveTuning,
    profile: BufferProfile,
    extraSegments: Int,
    segment: Duration?,
): LiveTuning {
    val target = base.targetOffset
    if (target == null || segment == null) return base
    var shifted = target + segment * (profile.offsetSegments + extraSegments)
    base.minOffset?.let { shifted = maxOf(shifted, it) }
    base.maxOffset?.let { shifted = minOf(shifted, it) }
    return base.copy(targetOffset = shifted)
}
