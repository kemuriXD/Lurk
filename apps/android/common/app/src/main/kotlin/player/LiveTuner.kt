package io.github.kemurixd.lurk.android.common.app.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.LivePlaybackSpeedControl
import io.github.kemurixd.lurk.playback.LiveTuning
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The player's live speed control, re-tunable while a stream plays. A `MediaController` can't change a live media
 * item's `LiveConfiguration` without the player re-preparing (HLS only updates an item in place when its live
 * configuration is unchanged), and `setTargetLiveOffsetOverrideUs` alone can't turn catch-up on after a prepare that
 * had none: the first segment length, and so the first target, arrives only after the first media playlist.
 *
 * So [tune] keeps the latest [LiveTuning] and the player applies it on its own playback thread, at its next call:
 * the window's live configuration (what HLS derived from the playlist and the media item) with the tuning's offsets
 * and speeds on top, handed to a [DefaultLivePlaybackSpeedControl]. The player calls [setLiveConfiguration] again on
 * every new window, and the tuning stays on top of each.
 *
 * [keepBehind] holds the target back where the stream itself can't be played any nearer (see [LiveEdge]).
 *
 * The delegate adds nothing on a rebuffer: the shared stall back-off moves the target instead.
 */
@UnstableApi
class LiveTuner(
    private val delegate: LivePlaybackSpeedControl =
        DefaultLivePlaybackSpeedControl.Builder().setTargetLiveOffsetIncrementOnRebufferMs(0).build(),
) : LivePlaybackSpeedControl {
    private val pending = AtomicReference<LiveTuning?>(null)

    // Written on the main thread only.
    private var asked: LiveTuning? = null
    private var nearest: Duration? = null

    /** What the player aims at, from any thread, and so what a seek back to live does too. Null without a target. */
    @Volatile
    var target: Duration? = null
        private set

    // Read and written on the player's playback thread only.
    private var tuning: LiveTuning? = null
    private var window: MediaItem.LiveConfiguration? = null

    /** Main thread. The player picks it up at its next call. */
    fun tune(tuning: LiveTuning) {
        asked = tuning
        update()
    }

    /** Main thread. Keeps the target at least [nearest] behind live from now on; null lifts that. */
    fun keepBehind(nearest: Duration?) {
        if (nearest == this.nearest) return
        this.nearest = nearest
        update()
    }

    private fun update() {
        val next = asked?.notNearerThan(nearest) ?: return
        target = next.targetOffset
        pending.set(next)
    }

    override fun setLiveConfiguration(liveConfiguration: MediaItem.LiveConfiguration) {
        pending.getAndSet(null)?.let { tuning = it }
        window = liveConfiguration
        delegate.setLiveConfiguration(tuning?.let { merge(liveConfiguration, it) } ?: liveConfiguration)
    }

    override fun setTargetLiveOffsetOverrideUs(liveOffsetUs: Long) {
        applyPending()
        delegate.setTargetLiveOffsetOverrideUs(liveOffsetUs)
    }

    override fun notifyRebuffer() = delegate.notifyRebuffer()

    override fun getAdjustedPlaybackSpeed(
        liveOffsetUs: Long,
        bufferedDurationUs: Long,
    ): Float {
        applyPending()
        return delegate.getAdjustedPlaybackSpeed(liveOffsetUs, bufferedDurationUs)
    }

    override fun getTargetLiveOffsetUs(): Long {
        applyPending()
        return delegate.targetLiveOffsetUs
    }

    private fun applyPending() {
        val next = pending.getAndSet(null) ?: return
        tuning = next
        // An override only comes from a seek to a position, which [Media3PlayerEngine.seekToLive] aims at the
        // tuning before this one: the new tuning wins over it.
        delegate.setTargetLiveOffsetOverrideUs(C.TIME_UNSET)
        window?.let { delegate.setLiveConfiguration(merge(it, next)) }
    }
}

/** This tuning with its target at least [nearest] behind live, and its other offsets moved along. */
internal fun LiveTuning.notNearerThan(nearest: Duration?): LiveTuning {
    val target = targetOffset
    if (target == null || nearest == null || target >= nearest) return this
    return copy(
        targetOffset = nearest,
        minOffset = minOffset?.let { maxOf(it, nearest) },
        maxOffset = maxOffset?.let { it + (nearest - target) },
    )
}

/** [window] with every offset [tuning] sets, and its speed range. A null offset keeps the window's. */
internal fun merge(
    window: MediaItem.LiveConfiguration,
    tuning: LiveTuning,
): MediaItem.LiveConfiguration {
    val builder = window.buildUpon()
    tuning.targetOffset?.let { builder.setTargetOffsetMs(it.inWholeMilliseconds) }
    tuning.minOffset?.let { builder.setMinOffsetMs(it.inWholeMilliseconds) }
    tuning.maxOffset?.let { builder.setMaxOffsetMs(it.inWholeMilliseconds) }
    return builder.setMinPlaybackSpeed(tuning.minSpeed).setMaxPlaybackSpeed(tuning.maxSpeed).build()
}

/** The media item's live configuration for a prepare with [tuning]. */
internal fun liveConfigurationOf(tuning: LiveTuning): MediaItem.LiveConfiguration =
    merge(MediaItem.LiveConfiguration.UNSET, tuning)

/**
 * The position in a live window [target] behind live: [now] (Unix time) less the window's [start] and [target], kept
 * inside the window and at least [edgeGap] (a segment) short of its end, so a seek never lands on the very edge with
 * nothing left to buffer. Null when the window's start or [duration] is unknown.
 */
internal fun livePositionMs(
    now: Long,
    start: Long,
    duration: Long,
    target: Duration,
    edgeGap: Duration,
): Long? {
    if (start == C.TIME_UNSET || duration == C.TIME_UNSET) return null
    val latest = (duration - edgeGap.inWholeMilliseconds).coerceAtLeast(0)
    return (now - start - target.inWholeMilliseconds).coerceIn(0, latest)
}

/** Kept short of the live edge on a seek when the segment length isn't known: Twitch's and Kick's usual length. */
private val DEFAULT_EDGE_GAP = 2.seconds

/**
 * Seeks [this] player [target] behind live in its current window (see [livePositionMs]; [segment] is the edge gap).
 * Without a target, or outside a live window with a known start, it goes to the window's default position: the media
 * item's target, or the playlist's own offset.
 */
internal fun Player.seekToLiveTarget(
    target: Duration?,
    segment: Duration?,
) {
    val timeline = currentTimeline
    val at =
        if (target == null || timeline.isEmpty) {
            null
        } else {
            val w = timeline.getWindow(currentMediaItemIndex, Timeline.Window())
            if (w.isLive) {
                livePositionMs(
                    w.currentUnixTimeMs,
                    w.windowStartTimeMs,
                    w.durationMs,
                    target,
                    segment ?: DEFAULT_EDGE_GAP,
                )
            } else {
                null
            }
        }
    if (at == null) seekToDefaultPosition() else seekTo(at)
}
