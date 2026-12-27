package io.github.kemurixd.lurk.android.common.app.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.android.common.app.player.PlayerCommands.toBundle
import io.github.kemurixd.lurk.feature.player.EngineError
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.MediaInfo
import io.github.kemurixd.lurk.feature.player.PlaybackStats
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.player.StartOptions
import io.github.kemurixd.lurk.playback.LiveTuning
import io.github.kemurixd.lurk.playback.PlaylistFetcher
import io.github.kemurixd.lurk.playback.ResolvedStream
import io.github.kemurixd.lurk.playback.Variant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration
import kotlin.time.Instant

private val log = Logger.withTag("PlayerEngine")

/**
 * What [Media3PlayerEngine] loads of a [ResolvedStream]: its session, the grant's headers, the master and the variants
 * listed in it.
 */
internal data class StreamSource(
    val fetcher: PlaylistFetcher,
    val headers: Map<String, String>,
    val masterUrl: String,
    val variants: List<Variant>,
) {
    override fun toString(): String = "StreamSource(variants=${variants.size})"
}

/**
 * The [PlayerEngine] over a `MediaController` connected to [PlaybackService], the same path the notification, lock
 * screen and headset use. It connects on the first [prepare] and stays connected; if the service goes away, the next
 * prepare connects again. Stats, rebuffers and the playhead come from [publisher], which the service fills in.
 *
 * Audio-only loads one variant playlist as the media item (the audio-only variant, or a video variant when there is
 * none), since Media3's HLS drops audio-only variants when video ones exist and turning the video track off
 * on the master would still fetch whichever muxed variant it was on. See [playbackPlan].
 *
 * Called on the main thread only, like the controller itself.
 */
@Suppress("TooManyFunctions") // One function per engine call.
class Media3PlayerEngine internal constructor(
    private val link: ControllerLink,
    private val current: CurrentSession,
    private val publisher: PlayerStatsPublisher,
) : PlayerEngine {
    constructor(context: Context, current: CurrentSession, stats: PlayerStatsPublisher) :
        this(MediaControllerLink(context), current, stats) {
        silenceMedia3()
    }

    private val mutableState = MutableStateFlow<EngineState>(EngineState.Idle)
    override val state: StateFlow<EngineState> = mutableState.asStateFlow()
    override val stalls: Flow<Unit> = publisher.stalls
    override val playhead: Flow<Instant> = publisher.playhead
    override val stats: StateFlow<PlaybackStats?> = publisher.stats
    override val stopRequests: Flow<Unit> = current.stopRequests

    private val mutablePlayer = MutableStateFlow<Player?>(null)

    /** The connected controller, for the video surface; null until the first prepare connects. */
    val player: StateFlow<Player?> = mutablePlayer.asStateFlow()

    private var connected: Player? = null
    private var source: StreamSource? = null
    private var loadedUrl: String? = null
    private var tuning = LiveTuning(null, null, null, 1f, 1f)
    private var variant: Variant? = null
    private var audioOnly = false
    private var media = MediaInfo("", "", null)

    /**
     * Set by a swap that loaded another playlist (audio-only on or off), and by a jump to live before there is a
     * window: the next window of the source goes to the tuned target, as a fresh open does once its target is known.
     * Without it a new item starts at the playlist's own offset, which on Kick sits several seconds further back.
     */
    private var seekOnNextWindow = false

    /**
     * Counts the loads and stops. A load that finds another number after waiting was replaced or stopped meanwhile and
     * must not touch the player any more.
     */
    private var turn = 0

    /** A load is under way: the player still has the stream before it, whose state is not the new one's. */
    private var loading = false

    /** Whether the stream being loaded is to play once it is in the player. */
    private var playLoaded = false

    /** The session whose first master [firstMaster] is: only that master's variant URLs are known to be current. */
    private var firstFetcher: PlaylistFetcher? = null
    private var firstMaster: String? = null

    private val listener =
        object : Player.Listener {
            override fun onTimelineChanged(
                timeline: Timeline,
                reason: Int,
            ) {
                val p = connected ?: return
                if (seekOnNextWindow && reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE) seekIfWindowReady(p)
            }

            override fun onEvents(
                player: Player,
                events: Player.Events,
            ) {
                if (player !== connected || loading) return
                mutableState.value =
                    engineStateOf(
                        player.playbackState,
                        player.playWhenReady,
                        player.playerError,
                        publisher.failedFormat,
                        suppressed = player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE,
                    )
            }
        }

    init {
        link.onDisconnected = {
            connected = null
            loadedUrl = null
            mutablePlayer.value = null
            if (mutableState.value != EngineState.Idle) mutableState.value = EngineState.Failed(EngineError.Unknown)
        }
    }

    override suspend fun prepare(
        stream: ResolvedStream,
        start: StartOptions,
    ) = load(
        StreamSource(stream.session, stream.headers, stream.masterUrl, stream.variants),
        start,
    )

    /** [prepare] for a [StreamSource]. */
    internal suspend fun load(
        source: StreamSource,
        start: StartOptions,
    ) {
        val mine = ++turn
        loading = true
        playLoaded = start.play
        mutableState.value = waitingState(playLoaded)
        try {
            val p = connect()
            when {
                turn != mine -> Unit
                p == null -> mutableState.value = EngineState.Failed(EngineError.Unknown)
                else -> loadInto(p, source, start, mine)
            }
        } finally {
            if (turn == mine) loading = false
        }
    }

    private suspend fun loadInto(
        p: Player,
        source: StreamSource,
        start: StartOptions,
        mine: Int,
    ) {
        // Awaited in order, so the player has its load control and tuning before the item loads. A newer stream
        // cancels this prepare at one of these awaits, before anything of this stream reaches the player.
        link.send(PlayerCommands.CONFIGURE, start.profile.toBundle())
        link.send(PlayerCommands.LIVE_TUNING, start.tuning.toBundle())
        if (turn != mine) return
        use(source, start)
        // Before the stream is in the player, so not a moment of one that is to stay paused is heard.
        if (!playLoaded) p.pause()
        p.setPlaybackSpeed(start.speed)
        apply(p, reload = true)
        if (playLoaded) p.play()
        mutableState.value = waitingState(playLoaded)
    }

    private fun use(
        source: StreamSource,
        start: StartOptions,
    ) {
        current.fetcher = source.fetcher
        current.headers = source.headers
        if (source.fetcher !== firstFetcher) {
            firstFetcher = source.fetcher
            firstMaster = source.masterUrl
        }
        this.source = source
        tuning = start.tuning
        variant = start.variant
        audioOnly = start.audioOnly
        media = start.media
    }

    override fun play() {
        if (loading) startLoadedWith(play = true) else connected?.play()
    }

    override fun pause() {
        if (loading) startLoadedWith(play = false)
        connected?.pause()
    }

    private fun startLoadedWith(play: Boolean) {
        playLoaded = play
        mutableState.value = waitingState(play)
    }

    /**
     * To the current tuning's target behind live. Without a target, or in a window with an unknown start, to the
     * window's default position: the media item's target, or the playlist's own offset. Before there is a window it
     * waits for that.
     */
    override fun seekToLive() {
        if (tuning.targetOffset != null && connected?.hasWindow() == false) {
            seekOnNextWindow = true
            return
        }
        val segment = publisher.stats.value?.segment
        val target = tuning.targetOffset?.let { nearestToLive(it, segment ?: Duration.ZERO) }
        connected?.seekToLiveTarget(target, segment)
    }

    override fun nearestToLive(
        target: Duration,
        segment: Duration,
    ): Duration = maxOf(target, publisher.nearest ?: target)

    /** Back to the tuned target as well: the new quality loads from there rather than from where the old one was. */
    override fun setVariant(variant: Variant?) {
        this.variant = variant
        connected?.let { if (!apply(it, reload = false)) seekWhenWindowReady(it) }
    }

    override fun setSpeed(speed: Float) {
        connected?.setPlaybackSpeed(speed)
    }

    override fun setAudioOnly(on: Boolean) {
        audioOnly = on
        connected?.let { if (!apply(it, reload = false)) seekWhenWindowReady(it) }
    }

    override fun setLiveTuning(tuning: LiveTuning) {
        this.tuning = tuning
        // Before the first prepare there is nothing to tune: prepare sends its own.
        link.post(PlayerCommands.LIVE_TUNING, tuning.toBundle())
    }

    override fun stop() {
        turn++
        loading = false
        current.clear()
        // The next stream must not read this one's stats before the service publishes its own.
        publisher.publish(null)
        publisher.nearest = null
        connected?.run {
            stop()
            clearMediaItems()
        }
        source = null
        loadedUrl = null
        seekOnNextWindow = false
        variant = null
        audioOnly = false
        mutableState.value = EngineState.Idle
    }

    /**
     * Brings the player in line with the current choices. Loads the plan's playlist when [reload] is set or when it
     * differs from the one loaded (switching audio-only on or off), which buffers again but never ends or stops. A
     * swap that loads another playlist goes back to the tuned target on the new source's first window. Returns
     * whether a playlist was loaded.
     */
    private fun apply(
        p: Player,
        reload: Boolean,
    ): Boolean {
        val source = source ?: return false
        val plan =
            playbackPlan(source.masterUrl, source.variants, variant, audioOnly, source.masterUrl == firstMaster)
        p.trackSelectionParameters = trackParameters(p.trackSelectionParameters, plan.pin, plan.videoOff)
        val load = reload || plan.url != loadedUrl
        if (load) {
            loadedUrl = plan.url
            p.setMediaItem(liveMediaItem(plan.url, tuning, media))
            p.prepare()
            seekOnNextWindow = !reload
            if (!reload) mutableState.value = waitingState(p.playWhenReady)
        }
        return load
    }

    /** Back to the tuned target now if the window is known, or else on the source's next window. */
    private fun seekWhenWindowReady(p: Player) {
        seekOnNextWindow = true
        seekIfWindowReady(p)
    }

    /** The pending seek, once the source has a live window to seek in: before that it would miss the target. */
    private fun seekIfWindowReady(p: Player) {
        val timeline = p.currentTimeline
        val window = if (timeline.isEmpty) null else timeline.getWindow(p.currentMediaItemIndex, Timeline.Window())
        if (window == null || window.isPlaceholder || window.windowStartTimeMs == C.TIME_UNSET) return
        seekOnNextWindow = false
        seekToLive()
    }

    /** The connected player, connecting first if needed; null if that fails. */
    private suspend fun connect(): Player? {
        val p =
            try {
                link.connect()
            } catch (e: CancellationException) {
                // This prepare was cancelled; the connection carries on for the next one.
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                // The class only: a message could name the session's internals.
                log.e { "Player connection failed: ${e::class.simpleName}" }
                null
            }
        if (p != null && connected !== p) {
            connected = p
            loadedUrl = null
            p.addListener(listener)
            mutablePlayer.value = p
        }
        return p
    }
}

/** Whether the source has published a window; until then the player shows a stand-in that has no place to seek to. */
private fun Player.hasWindow(): Boolean {
    val timeline = currentTimeline
    return !timeline.isEmpty && !timeline.getWindow(currentMediaItemIndex, Timeline.Window()).isPlaceholder
}

/** Not the channel or URL: other apps' controllers can read the media ID. */
private const val MEDIA_ID = "live"

/**
 * The media item for a live playlist [url]. The URL rides only in the item's local configuration, which Media3 never
 * sends to another process; the ID and the public metadata ([media]: names, title and a public image URL) hold nothing
 * of it. The subtitle goes in as the artist too, which is what System UI shows under the title.
 */
internal fun liveMediaItem(
    url: String,
    tuning: LiveTuning,
    media: MediaInfo,
): MediaItem =
    MediaItem
        .Builder()
        .setMediaId(MEDIA_ID)
        .setUri(url)
        .setMimeType(MimeTypes.APPLICATION_M3U8)
        .setLiveConfiguration(liveConfigurationOf(tuning))
        .setMediaMetadata(
            MediaMetadata
                .Builder()
                .setTitle(media.title)
                .setDisplayTitle(media.title)
                .setArtist(media.subtitle)
                .setSubtitle(media.subtitle)
                .setArtworkUri(media.artworkUrl?.let(Uri::parse))
                .setIsPlayable(true)
                .build(),
        ).build()
