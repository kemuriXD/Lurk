package io.github.kemurixd.lurk.android.common.app.player

import io.github.kemurixd.lurk.playback.PlaylistFetcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * The in-process link between [Media3PlayerEngine] and [PlaybackService]: which session the player's playlist loads go
 * through, the grant's headers for its segments, and the service's requests to stop.
 *
 * [fetcher] and [headers] are written on the main thread and read on the player's loader threads.
 */
class CurrentSession {
    /** The playing stream's session; null while nothing is prepared. Set before the media item, cleared on stop. */
    @Volatile
    var fetcher: PlaylistFetcher? = null

    /** The grant's headers, sent with every segment. Never logged. */
    @Volatile
    var headers: Map<String, String> = emptyMap()

    private val stops =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** The service asks for playback to stop: the task was removed or the notification dismissed. */
    val stopRequests: SharedFlow<Unit> = stops.asSharedFlow()

    fun requestStop() {
        stops.tryEmit(Unit)
    }

    fun clear() {
        fetcher = null
        headers = emptyMap()
    }
}
