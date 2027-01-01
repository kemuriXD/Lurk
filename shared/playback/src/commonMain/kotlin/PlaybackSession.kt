package io.github.kemurixd.lurk.playback

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.playback.ads.AdDetector
import io.github.kemurixd.lurk.playback.ads.AdTracker
import io.github.kemurixd.lurk.playback.hls.KickDates
import io.github.kemurixd.lurk.playback.hls.MediaPlaylist
import io.github.kemurixd.lurk.playback.proxy.Route
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Instant

sealed interface PlaybackEvent {
    /**
     * The player must re-prepare with [masterUrl]: the session moved to a new route or took a fresh grant. Only the
     * URL is carried; the player reads the new variants (and their URLs) from the master it then loads.
     */
    data class Reload(
        val masterUrl: String,
    ) : PlaybackEvent
}

/**
 * The [end] of a playlist by the stream's own dates, and the service's time in it. Twitch leaves that one at the time
 * of the first request.
 */
class NewestPiece(
    val end: Instant,
    val serverTime: Instant?,
)

/** Fetches one playlist. Public so the player's data source can take a fake in tests. */
interface PlaylistFetcher {
    suspend fun fetch(url: String): Outcome<String>
}

/**
 * Serves every playlist request of one stream and keeps its route, proxy status and ad state.
 *
 * **Contract for the player:** only playlist (`.m3u8`) URLs go through [fetch]; media segments always load straight
 * from the CDN and never touch this class. [fetch] may be called concurrently, for the master and each rendition.
 *
 * - Every playlist goes over the current route, so a proxied session proxies the master and every media refresh. A
 *   template route only rewrites the master: its media playlists go direct.
 * - When a proxy fails a request, the same URL is retried on the next HTTP proxy and the session moves there. When
 *   none is left the session plays direct with [ProxyStatus.Unavailable]. A proxy problem never stops playback, and a
 *   session that should be proxied never goes direct without saying so.
 * - The first fetch of the resolved master URL, within 10 s of the resolve, is answered with the text the resolve
 *   already fetched, unless a Reload came first, so the player does not fetch the master twice.
 * - A playlist 403 is returned at once. Beside it, in the session's own scope, a fresh grant is taken, the route is
 *   picked again and [PlaybackEvent.Reload] is emitted, at most once per 30 s.
 * - Twitch media playlists feed the ad tracker and [typicalSegment]. A refresh fetched on a route the session has
 *   since reloaded away from feeds [typicalSegment] only. In [ProxyMode.WHEN_ADS_DETECTED] the first stitched ad
 *   seen on the direct route moves the session onto the proxies for good, with a Reload. Cues never do.
 * - [fetch] never throws, except to cancel. Background route work that fails unexpectedly leaves the route as it
 *   was.
 * - [AdPolicy.UNTOUCHED] (Kick) playlists get no tracker and no proxy.
 * - The dates in Kick's media playlists are put right (see [KickDates]); all else in them stays as it came. Twitch's
 *   playlists and every master are handed on letter for letter: Twitch's ads are timed by the dates in its playlists.
 *
 * Route changes are serialised without locking ordinary fetches; see [SessionRouting]. Built by [PlaylistResolver]
 * only. The session keeps a child job in the caller's scope until [close], so call it when the stream ends. Cancel
 * collectors of [proxyStatus] and [events] at or before [close]: a route change racing [close] can still
 * publish one last value.
 */
class PlaybackSession internal constructor(
    channel: ChannelRef,
    source: PlaybackSource,
    settings: ProxySettings,
    private val router: StreamRouter,
    parent: CoroutineScope,
    initial: Opening,
    codecs: CodecSupport,
) : PlaylistFetcher,
    AutoCloseable {
    /** The session's own child of the caller's scope. A supervisor, so a failing tracker task stays in here. */
    private val job = SupervisorJob(parent.coroutineContext[Job])
    private val scope =
        CoroutineScope(parent.coroutineContext + job + router.dispatchers.default + backstop)
    private val routing =
        SessionRouting(
            channel,
            source,
            settings,
            router,
            scope,
            initial,
            codecs,
            onRouteReload = { tracker?.onReload(it) },
        )
    private val mutableTypical = MutableStateFlow<Duration?>(null)

    private val tracker: AdTracker? =
        if (source.adPolicy == AdPolicy.TWITCH_DETECT_AND_PROXY) {
            AdTracker(AdDetector(router.markers), scope, router.timeSource) { routing.current.route is Route.ViaProxy }
        } else {
            null
        }

    /** Null for Twitch. One for the whole session, because it counts on from the playlists before. */
    private val kickDates = if (channel.platform == Platform.KICK) KickDates() else null

    /** Held only while a playlist that has come is read, never during a request. */
    private val datesLock = Mutex()

    /** Internal: a proxy route holds its credentials. The player follows [proxyStatus] instead. */
    internal val route: StateFlow<Route> = routing.route
    val adState: StateFlow<AdState> = tracker?.state ?: MutableStateFlow<AdState>(AdState.None).asStateFlow()
    val proxyStatus: StateFlow<ProxyStatus> = routing.status

    /** Not replayed: collect it for the whole session. */
    val events: SharedFlow<PlaybackEvent> = routing.events

    /** The median segment length of the last Twitch media playlist; null until one arrives, and always for Kick. */
    val typicalSegment: StateFlow<Duration?> = mutableTypical.asStateFlow()

    private val mutableNewest = MutableStateFlow<NewestPiece?>(null)

    /**
     * The newest piece of the last media playlist, of both services; a new value for each playlist. One with ads
     * changes nothing: a whole break is listed at once, with dates that are still to come.
     */
    val newest: StateFlow<NewestPiece?> = mutableNewest.asStateFlow()

    /** Fetches a playlist (never a segment) and returns its text, for Kick with the right dates. */
    override suspend fun fetch(url: String): Outcome<String> {
        val (used, outcome) = routing.fetch(url)
        return when (outcome) {
            is Outcome.Success -> {
                val text = withRightDates(outcome.value, url)
                inspect(text, used)
                Outcome.Success(text)
            }

            is Outcome.Failure -> {
                if (outcome.error == FORBIDDEN) routing.reResolveSoon()
                outcome
            }
        }
    }

    /** The program date-time on screen, so a player that starts inside an ad break counts it down correctly. */
    fun reportPlayhead(programDateTime: Instant) {
        tracker?.reportPlayhead(programDateTime)
    }

    /** Stops the ad tracker and cancels the session's coroutines. The caller's scope keeps running. */
    override fun close() {
        routing.close()
        tracker?.close()
        job.cancel()
    }

    private suspend fun withRightDates(
        text: String,
        url: String,
    ): String {
        val dates = kickDates ?: return text
        return withContext(router.dispatchers.default) { datesLock.withLock { dates.corrected(text, url) } }
    }

    /** Parses a media playlist off the main thread, notes its [newest] piece and feeds Twitch's tracker. */
    private suspend fun inspect(
        text: String,
        used: RouteState,
    ) {
        val hasAds =
            withContext(router.dispatchers.default) {
                val playlist = MediaPlaylist.parse(text) ?: return@withContext false
                if (tracker != null) playlist.typicalSegment?.let { mutableTypical.value = it }
                val hasAds = tracker?.onMediaPlaylist(playlist, used.generation)?.hasStitched == true
                if (!hasAds) playlist.end()?.let { mutableNewest.value = NewestPiece(it, playlist.serverTime) }
                hasAds
            }
        if (hasAds) routing.onStitchedAd(used)
    }

    /** Null when the playlist has no dates. */
    private fun MediaPlaylist.end(): Instant? =
        segments.fold(null as Instant?) { end, piece -> (piece.programDateTime ?: end)?.plus(piece.duration) }

    private companion object {
        val FORBIDDEN = LurkError.Http(403)

        /**
         * Last resort for a session task that throws. [SessionRouting] already catches its own failures; this only
         * keeps a missed one from reaching the platform's default handler. Only the type is logged: messages can
         * carry URLs.
         */
        val backstop =
            CoroutineExceptionHandler { _, e ->
                Logger.withTag("PlaybackSession").w { "Session task failed: ${e::class.simpleName}" }
            }
    }
}
