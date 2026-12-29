package io.github.kemurixd.lurk.android.common.app.player

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * How near to live a stream can be played without running dry. The player asks for a new playlist once per declared
 * target duration, which on Twitch and Kick is three segments, so what it has must last that long. A nearer target
 * would hold playback at the very end of the buffer, stalling every few seconds.
 *
 * Everything is measured on the device's own clock, as the player's distance from live is. A clock that is wrong shifts
 * both alike.
 */
internal class LiveEdge {
    private val recent = ArrayDeque<Duration>()

    /** Null until a playlist has come. */
    val nearest: Duration? get() = recent.maxOrNull()

    /** A playlist whose newest segment ended [age] ago has come, and the next one is asked for after [every]. */
    fun onPlaylist(
        age: Duration,
        every: Duration,
    ) {
        recent += age + every + ON_ITS_WAY
        if (recent.size > REMEMBERED) recent.removeFirst()
    }

    fun reset() = recent.clear()

    private companion object {
        /** For the playlist and the first segment in it to load. */
        val ON_ITS_WAY = 1.seconds

        /** Playlists a late segment is remembered for: about half a minute. */
        const val REMEMBERED = 5
    }
}
