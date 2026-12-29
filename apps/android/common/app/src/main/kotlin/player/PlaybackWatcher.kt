package io.github.kemurixd.lurk.android.common.app.player

import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsManifest
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import io.github.kemurixd.lurk.feature.player.PlaybackStats
import kotlin.time.Duration
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Watches [PlaybackService]'s current player and publishes what a `MediaController` doesn't carry: the stats line and
 * the playhead once a second and with a new stream's first window, each rebuffer, and the format a renderer failed on.
 * It also recovers from falling behind the live window by jumping back to the tuned live target
 * ([BehindLiveRecovery]), and from a play that would resume far behind live ([ResumeAtLive]). It watches the service's
 * player itself, so every play counts: the app's own button, the notification, a headset key and another app's
 * controller.
 *
 * It also pauses when another app takes the sound for a while, such as a phone call. Media3 only holds playback back
 * then and carries on by itself afterwards, but a stream starts again only when the viewer says so.
 */
@Suppress("TooManyFunctions") // Most are the listener's callbacks.
@UnstableApi
internal class PlaybackWatcher(
    private val publisher: PlayerStatsPublisher,
    target: () -> Duration? = { null },
    /** Told how near to live the stream can be played, as [LiveEdge] measures it. */
    private val onNearest: (Duration?) -> Unit = {},
    /** What a change of play-when-ready goes to; [ResumeAtLive] unless a test listens in. */
    onPlay: ((Player, Boolean, Int) -> Unit)? = null,
) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private val window = Timeline.Window()
    private var player: ExoPlayer? = null
    private var wasReady = false
    private var seeking = false
    private val segment = { (player?.currentManifest as? HlsManifest)?.mediaPlaylist?.let(::typicalSegmentOf) }
    private val recovery = BehindLiveRecovery(target, segment)
    private val edge = LiveEdge()
    private var newItemComing = false
    private val onPlay = onPlay ?: ResumeAtLive(target, segment)::onPlayWhenReadyChanged

    private val tick =
        object : Runnable {
            override fun run() {
                player?.let(::publish)
                handler.postDelayed(this, TICK.inWholeMilliseconds)
            }
        }

    /** Watches [next] from now on, instead of the player before it. */
    fun watch(next: ExoPlayer) {
        player?.removeListener(this)
        player = next
        wasReady = false
        seeking = false
        recovery.reset()
        forgetEdge()
        next.addListener(this)
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    /**
     * Another stream is about to be loaded. Until the player has it, it still has the one before, whose stats are not
     * to be taken for the new one's.
     */
    fun expectNewItem() {
        newItemComing = true
        publisher.publish(null)
    }

    fun release() {
        handler.removeCallbacks(tick)
        player?.removeListener(this)
        player = null
        publisher.publish(null)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        val player = player ?: return
        when (playbackState) {
            Player.STATE_BUFFERING -> {
                if (wasReady && player.playWhenReady && !seeking) publisher.stall()
                wasReady = false
            }

            Player.STATE_READY -> {
                wasReady = true
                seeking = false
            }

            else -> {
                wasReady = false
                seeking = false
            }
        }
    }

    override fun onPlayWhenReadyChanged(
        playWhenReady: Boolean,
        reason: Int,
    ) {
        player?.let { onPlay(it, playWhenReady, reason) }
    }

    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) player?.pause()
    }

    override fun onTimelineChanged(
        timeline: Timeline,
        reason: Int,
    ) {
        // A new media item (a prepare or a reload) buffers from scratch: that isn't a stall.
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
            wasReady = false
            newItemComing = false
            forgetEdge()
            recovery.onNewItem()
        }
        player?.let {
            // First, because the recovery aims at a target this can move.
            if (reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE) measureEdge(it)
            recovery.onTimelineChanged(it, reason)
            // Before anything has played, the target depends on this. A tick later, what has loaded by then is wasted.
            if (reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE && !wasReady) publish(it)
        }
    }

    private fun measureEdge(player: ExoPlayer) {
        val playlist = (player.currentManifest as? HlsManifest)?.mediaPlaylist ?: return
        val now = player.currentTimeline.getWindow(player.currentMediaItemIndex, window)
        if (!now.isLive || now.windowStartTimeMs == C.TIME_UNSET || now.durationMs == C.TIME_UNSET) return
        val age = now.currentUnixTimeMs - now.windowStartTimeMs - now.durationMs
        edge.onPlaylist(age.milliseconds, playlist.targetDurationUs.microseconds)
        tellEdge()
    }

    private fun forgetEdge() {
        edge.reset()
        tellEdge()
    }

    private fun tellEdge() {
        publisher.nearest = edge.nearest
        onNearest(edge.nearest)
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) seeking = true
    }

    override fun onPlayerErrorChanged(error: PlaybackException?) {
        publisher.failedFormat = (error as? ExoPlaybackException)?.rendererFormat
    }

    override fun onPlayerError(error: PlaybackException) {
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) player?.let(recovery::onError)
    }

    private fun publish(player: ExoPlayer) {
        if (newItemComing) return
        if (player.playbackState == Player.STATE_IDLE || player.currentMediaItem == null) {
            publisher.publish(null)
            return
        }
        publisher.publish(statsOf(player))
        if (player.isPlaying) programDateTime(player)?.let(publisher::playhead)
    }

    /** The wall-clock time of the frame on screen, from the playlist's program date-time. */
    private fun programDateTime(player: ExoPlayer): Instant? {
        val timeline = player.currentTimeline
        val start =
            if (timeline.isEmpty) {
                C.TIME_UNSET
            } else {
                timeline
                    .getWindow(
                        player.currentMediaItemIndex,
                        window,
                    ).windowStartTimeMs
            }
        return if (start == C.TIME_UNSET) null else Instant.fromEpochMilliseconds(start + player.currentPosition)
    }

    private companion object {
        val TICK = 1_000.milliseconds
    }
}

/** The stats line for [player]: its video format, buffer, distance from live, dropped frames and segment length. */
@UnstableApi
internal fun statsOf(player: ExoPlayer): PlaybackStats {
    val format = player.videoFormat
    return PlaybackStats(
        width = format?.width?.known(),
        height = format?.height?.known(),
        frameRate = format?.frameRate?.takeIf { it != Format.NO_VALUE.toFloat() },
        codec = format?.sampleMimeType?.let(::videoCodecOf),
        bitrate = format?.bitrate?.known()?.toLong(),
        bufferAhead = player.totalBufferedDuration.milliseconds,
        latency = liveDelayOf(player),
        droppedFrames = player.videoDecoderCounters?.droppedBufferCount ?: 0,
        segment = (player.currentManifest as? HlsManifest)?.mediaPlaylist?.let(::typicalSegmentOf),
    )
}

/** How far behind live [player] is, or null while unknown. It grows while the player is paused. */
internal fun liveDelayOf(player: Player): Duration? =
    player.currentLiveOffset.takeIf { it != C.TIME_UNSET }?.milliseconds

/**
 * The median segment length of [playlist]: what the stream actually cuts, which on Twitch is a third of the declared
 * target duration. Null when it lists no segments.
 */
internal fun typicalSegmentOf(playlist: HlsMediaPlaylist): Duration? {
    val lengths = playlist.segments.map { it.durationUs }.sorted()
    return if (lengths.isEmpty()) null else lengths[lengths.size / 2].microseconds
}

private fun Int.known(): Int? = takeIf { it != Format.NO_VALUE }

/**
 * Recovers from falling behind the live window: Media3's documented seek to the default position and prepare, then,
 * on the re-prepared source's first window, a seek to the tuned [target] (see [seekToLiveTarget]). The default
 * position is only the media item's or the playlist's own offset, which on Kick is far behind the tuned target.
 *
 * A new item starts at the target it was given, before anyone knew how near to live the stream can be played. If that
 * was too near, it moves back on its first window, while nothing is on screen yet.
 */
internal class BehindLiveRecovery(
    private val target: () -> Duration?,
    private val segment: () -> Duration?,
) {
    private var pending = false
    private var starting = false

    fun onNewItem() {
        pending = false
        starting = true
    }

    fun onError(player: Player) {
        player.seekToDefaultPosition()
        player.prepare()
        pending = target() != null
    }

    fun onTimelineChanged(
        player: Player,
        reason: Int,
    ) {
        if (reason != Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE || player.currentTimeline.isEmpty) return
        val move = pending || (starting && isTooNear(player))
        pending = false
        starting = false
        if (move) player.seekToLiveTarget(target(), segment())
    }

    private fun isTooNear(player: Player): Boolean {
        val target = target()
        val delay = liveDelayOf(player)
        return target != null && delay != null && delay < target
    }

    fun reset() {
        pending = false
        starting = false
    }
}

/**
 * Plays a live stream from near live after a pause. A paused stream falls a second further behind for every second it
 * stays paused, and catch-up at a few percent takes minutes to win that back: a play the viewer asked for (from any
 * controller) that would resume more than one segment behind the target jumps to the tuned [target] first. Without a
 * tuned target the window's own (the playlist's) decides, and the seek goes to the window's default position.
 */
internal class ResumeAtLive(
    private val target: () -> Duration?,
    private val segment: () -> Duration?,
) {
    private val window = Timeline.Window()

    fun onPlayWhenReadyChanged(
        player: Player,
        playWhenReady: Boolean,
        reason: Int,
    ) {
        val asked = playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
        if (asked && isBehind(player)) player.seekToLiveTarget(target(), segment())
    }

    /** More than one segment behind the tuned target, or the window's own without one; false while unknown. */
    private fun isBehind(player: Player): Boolean {
        if (player.playbackState == Player.STATE_IDLE || player.currentTimeline.isEmpty) return false
        val offset = liveDelayOf(player)
        val aim = target() ?: windowTarget(player)
        return offset != null && aim != null && offset > aim + (segment() ?: DEFAULT_SEGMENT)
    }

    private fun windowTarget(player: Player): Duration? =
        player.currentTimeline
            .getWindow(player.currentMediaItemIndex, window)
            .liveConfiguration
            ?.targetOffsetMs
            ?.takeIf { it != C.TIME_UNSET }
            ?.milliseconds

    private companion object {
        /** Twitch's and Kick's usual segment length, while the playlist's isn't known. */
        val DEFAULT_SEGMENT = 2.seconds
    }
}
