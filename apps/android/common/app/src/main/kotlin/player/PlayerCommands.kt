package io.github.kemurixd.lurk.android.common.app.player

import android.os.Bundle
import androidx.media3.session.SessionCommand
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.LiveTuning
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * The custom session commands [Media3PlayerEngine] sends [PlaybackService], for what a `MediaController` has no
 * command for. Only the app's own controllers get them.
 */
internal object PlayerCommands {
    /** Builds the player with a load control for the buffer profile in the extras, before the next media item. */
    val CONFIGURE = SessionCommand("io.github.kemurixd.lurk.player.CONFIGURE", Bundle.EMPTY)

    /** Re-tunes the live speed control (see [LiveTuner]) without re-preparing. */
    val LIVE_TUNING = SessionCommand("io.github.kemurixd.lurk.player.LIVE_TUNING", Bundle.EMPTY)

    val ALL = listOf(CONFIGURE, LIVE_TUNING)

    /** The notification's Stop button: closes the stream as the in-app close does. The notification's only command. */
    val STOP = SessionCommand("io.github.kemurixd.lurk.player.STOP", Bundle.EMPTY)

    private const val MIN_BUFFER = "minBufferMs"
    private const val MAX_BUFFER = "maxBufferMs"
    private const val PLAYBACK_BUFFER = "playbackBufferMs"
    private const val REBUFFER_BUFFER = "rebufferBufferMs"
    private const val TARGET = "targetOffsetMs"
    private const val MIN_OFFSET = "minOffsetMs"
    private const val MAX_OFFSET = "maxOffsetMs"
    private const val MIN_SPEED = "minSpeed"
    private const val MAX_SPEED = "maxSpeed"

    fun BufferProfile.toBundle(): Bundle = loadControlOf(this).toBundle()

    fun LoadControlSpec.toBundle(): Bundle =
        Bundle().apply {
            putInt(MIN_BUFFER, minBufferMs)
            putInt(MAX_BUFFER, maxBufferMs)
            putInt(PLAYBACK_BUFFER, playbackBufferMs)
            putInt(REBUFFER_BUFFER, rebufferBufferMs)
        }

    fun Bundle.toLoadControlSpec(): LoadControlSpec =
        LoadControlSpec(getInt(MIN_BUFFER), getInt(MAX_BUFFER), getInt(PLAYBACK_BUFFER), getInt(REBUFFER_BUFFER))

    fun LiveTuning.toBundle(): Bundle =
        Bundle().apply {
            targetOffset?.let { putLong(TARGET, it.inWholeMilliseconds) }
            minOffset?.let { putLong(MIN_OFFSET, it.inWholeMilliseconds) }
            maxOffset?.let { putLong(MAX_OFFSET, it.inWholeMilliseconds) }
            putFloat(MIN_SPEED, minSpeed)
            putFloat(MAX_SPEED, maxSpeed)
        }

    fun Bundle.toLiveTuning(): LiveTuning =
        LiveTuning(
            targetOffset = duration(TARGET),
            minOffset = duration(MIN_OFFSET),
            maxOffset = duration(MAX_OFFSET),
            minSpeed = getFloat(MIN_SPEED, 1f),
            maxSpeed = getFloat(MAX_SPEED, 1f),
        )

    private fun Bundle.duration(key: String): Duration? = if (containsKey(key)) getLong(key).milliseconds else null
}

/** `DefaultLoadControl`'s four streaming buffer durations, in milliseconds. */
internal data class LoadControlSpec(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val playbackBufferMs: Int,
    val rebufferBufferMs: Int,
)

internal fun loadControlOf(profile: BufferProfile): LoadControlSpec =
    LoadControlSpec(
        minBufferMs = profile.minBuffer.inWholeMilliseconds.toInt(),
        maxBufferMs = profile.maxBuffer.inWholeMilliseconds.toInt(),
        playbackBufferMs = profile.playbackBuffer.inWholeMilliseconds.toInt(),
        rebufferBufferMs = profile.rebufferBuffer.inWholeMilliseconds.toInt(),
    )
