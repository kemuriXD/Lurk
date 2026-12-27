package io.github.kemurixd.lurk.android.common.app.player

import androidx.media3.common.Format
import io.github.kemurixd.lurk.feature.player.PlaybackStats
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * What [PlaybackService] sees of its ExoPlayer that a `MediaController` does not carry: the stats line, rebuffers,
 * the program date-time on screen and the format a renderer failed on. The service writes, [Media3PlayerEngine]
 * reads, both on the main thread. Host-free: no URL, host or header.
 */
class PlayerStatsPublisher {
    private val mutableStats = MutableStateFlow<PlaybackStats?>(null)
    val stats: StateFlow<PlaybackStats?> = mutableStats.asStateFlow()

    private val mutableStalls = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = OVERFLOW)
    val stalls: Flow<Unit> = mutableStalls.asSharedFlow()

    private val mutablePlayhead = MutableSharedFlow<Instant>(extraBufferCapacity = 1, onBufferOverflow = OVERFLOW)
    val playhead: Flow<Instant> = mutablePlayhead.asSharedFlow()

    /** The format of the renderer behind the last player error, read once by the engine to name the codec. */
    @Volatile
    var failedFormat: Format? = null

    /** How near to live the stream can be played (see [LiveEdge]); null while unknown. */
    @Volatile
    var nearest: Duration? = null

    fun publish(stats: PlaybackStats?) {
        mutableStats.value = stats
    }

    fun stall() {
        mutableStalls.tryEmit(Unit)
    }

    fun playhead(at: Instant) {
        mutablePlayhead.tryEmit(at)
    }

    private companion object {
        val OVERFLOW = BufferOverflow.DROP_OLDEST
    }
}
