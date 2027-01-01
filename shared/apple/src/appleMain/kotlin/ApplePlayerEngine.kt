package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.common.DeviceTime
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.feature.player.EngineError
import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.PlaybackStats
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.player.StartOptions
import io.github.kemurixd.lurk.feature.player.isBehindLive
import io.github.kemurixd.lurk.playback.LiveTuning
import io.github.kemurixd.lurk.playback.PlaybackSession
import io.github.kemurixd.lurk.playback.ResolvedStream
import io.github.kemurixd.lurk.playback.Variant
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** AVPlayer never plays nearer to the playlist's end than this many pieces. */
private const val PIECES_KEPT = 3

/** From a piece's recording to its place in the playlist: with 2 s pieces, streams were measured up to 11 s behind. */
private val ON_ITS_WAY = 4.seconds

/** The same, counted from when the newest piece is first seen: its load, and pieces that come unevenly. */
private val AFTER_NEWEST = 3.seconds

/** The ends that count, from the last playlists. The picture needs about as many pieces to get to a new one. */
private const val ENDS_KEPT = 6

/** The pieces of both services, until the stream's own playlist has been read. */
private val USUAL_PIECE = 2.seconds

/** After about 50 s of pause, AVPlayer on Apple TV stops reading the playlist and loses its place in the stream. */
internal val TV_KEEPS_ITS_PLACE = 45.seconds

/** A jump is seen, so there has to be this much to win. What a pause leaves over counts for the next one. */
private val WORTH_A_JUMP = 0.3.seconds

/** A distance this near to the one a jump was for is still that one: no jump is exact. */
private val SAME_PLACE = 0.5.seconds

/** How long a refused master waits for a new address. The shared controller waits 10 s for a picture. */
private val NEW_ADDRESS = 8.seconds

private val REFUSED = LurkError.Http(403)

/**
 * The [PlayerEngine] over an [ApplePlayer]. The app attaches its player once and reports what it does; the shared
 * controller gives the orders. Everything but [playlist] is used on the main thread only.
 *
 * - Every [prepare] is a load with an id of its own. A report with an older id changes nothing.
 * - A stream prepared before a player is attached waits for one, with every order given meanwhile. A player attached in
 *   the place of another takes its stream over.
 * - Whether a stream should play is decided here, by the last order or by the system's own controls. So a paused stream
 *   that is still loading is [EngineState.Paused], whatever the player calls it.
 * - Play after a pause goes back to where the picture was before it, counted from live. If that was too far behind, or
 *   isn't known, it goes to live.
 * - A stream that was paused for longer than [keepsItsPlace] is loaded again when it plays, and so is one whose player
 *   refuses a jump to live. A load starts at live, and the last picture stays until it is there.
 * - Choosing a quality, a speed or audio only does nothing yet: AVPlayer picks the quality by itself and plays at
 *   normal speed, with the picture.
 *
 * No text of this class, its states or its errors holds an address.
 */
@Suppress("TooManyFunctions")
class ApplePlayerEngine internal constructor(
    private val dispatchers: DispatcherProvider,
    private val clock: Clock = Clock.System,
    private val keepsItsPlace: Duration = Duration.INFINITE,
    // Has to go on while the device sleeps.
    private val timeSource: TimeSource = DeviceTime,
) : PlayerEngine {
    /** [firstId] is the first load of the same [session]: a renewed grant loads again within one session. */
    private class Load(
        val id: Int,
        val firstId: Int,
        val session: PlaybackSession,
        val address: String,
        var play: Boolean,
        var target: Duration?,
        var piece: Duration?,
        val ends: ArrayDeque<NewestEnd>,
        /** Loaded again at the same address, which may have run out by now. */
        val isRepeat: Boolean,
    ) {
        /** Since when it is paused, or null. */
        var pausedAt: TimeMark? = null

        /** How far behind live the picture on screen was when it last moved, or null while that isn't known. */
        var distance: Duration? = null

        /** The [distance] to come back to after a pause. */
        var place: Duration? = null

        /** Since when it gets further behind for standing still, paused or stalled, or null. */
        var standsSince: TimeMark? = null

        /** Null while AVPlayer's own distance is far enough, which is the one that was measured to play smoothly. */
        val behindLive: Double?
            get() = target?.takeIf { it > (piece ?: USUAL_PIECE) * PIECES_KEPT }?.toDouble(DurationUnit.SECONDS)
    }

    /** The [end] of a playlist by the stream's dates, and its [age] on the device's clock when it was first seen. */
    private class NewestEnd(
        val end: Instant,
        val age: Duration,
    )

    private var player: ApplePlayer? = null
    private var current: Load? = null
    private var lastId = 0
    private var closed = false

    private val mutableState = MutableStateFlow<EngineState>(EngineState.Idle)
    override val state: StateFlow<EngineState> = mutableState.asStateFlow()

    private val mutableStalls =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val stalls: Flow<Unit> = mutableStalls.asSharedFlow()

    private val mutablePlayhead = MutableStateFlow<Instant?>(null)
    override val playhead: Flow<Instant> = mutablePlayhead.filterNotNull()

    /** Only the delay and the piece length. The delay is null whenever it isn't known to be right. */
    private val mutableStats = MutableStateFlow<PlaybackStats?>(null)
    override val stats: StateFlow<PlaybackStats?> = mutableStats.asStateFlow()

    /** Nothing outside the app can ask for a stop here. */
    override val stopRequests: Flow<Unit> = emptyFlow()

    /** Hands over the player, which gets the stream that waits for it. The engine keeps it until the core closes. */
    fun attach(player: ApplePlayer) {
        if (closed || player === this.player) return
        val load = current
        if (load != null) this.player?.unload()
        this.player = player
        if (load != null) start(load.session, load.address, load.play, load.target)
    }

    /**
     * The text of the playlist at [address] for the player's resource loader, or null when it can't be had: then the
     * request has failed. [address] and [id] are as the player got them. From any thread.
     */
    suspend fun playlist(
        id: Int,
        address: String,
    ): String? {
        val real = realAddress(address)
        val load = withContext(dispatchers.main) { loadFor(id) }
        if (real == null || load == null) return null
        return when (val answer = load.session.fetch(real)) {
            is Outcome.Success -> {
                read(id, answer.value)
                applePlaylist(answer.value, real)
            }

            is Outcome.Failure -> {
                // The session has asked for a new address, and the load that comes with it takes this one's place.
                if (load.isRepeat && address == load.address && answer.error == REFUSED) delay(NEW_ADDRESS)
                null
            }
        }
    }

    private suspend fun read(
        id: Int,
        text: String,
    ) {
        val now = clock.now()
        val piece = typicalPiece(text) ?: return
        val end = newestEnd(text)?.let { NewestEnd(it, now - it) }
        withContext(dispatchers.main) { onPieces(id, piece, end) }
    }

    /** What the player is doing now with the stream of load [id]. */
    fun onState(
        id: Int,
        state: ApplePlayerState,
    ) {
        val load = current?.takeIf { it.id == id && !isOver } ?: return
        when (state) {
            ApplePlayerState.BUFFERING -> {
                if (load.standsSince == null) load.standsSince = timeSource.markNow()
                mutableState.value = if (load.play) EngineState.Buffering else EngineState.Paused
            }

            ApplePlayerState.PLAYING -> {
                onPlaying(load)
            }

            ApplePlayerState.PAUSED -> {
                hold(load)
            }

            ApplePlayerState.ENDED -> {
                mutableState.value = EngineState.Ended
            }

            ApplePlayerState.NETWORK_FAILED -> {
                mutableState.value = EngineState.Failed(EngineError.Network)
            }

            ApplePlayerState.STREAM_FAILED -> {
                mutableState.value = EngineState.Failed(EngineError.Source)
            }
        }
    }

    /** Without an order, and after a pause, that comes from the system's own controls. */
    private fun onPlaying(load: Load) =
        when {
            load.hasLostItsPlace -> {
                loadAgain(load, play = true)
            }

            load.hasToJump -> {
                // It has to stand still, or it would be seen and heard where it was.
                player?.pause()
                goOn(load)
            }

            else -> {
                load.goesOn()
                mutableState.value = EngineState.Playing
            }
        }

    /** The picture of load [id] stopped to wait for more, after it had played. */
    fun onStall(id: Int) {
        if (current?.id == id) mutableStalls.tryEmit(Unit)
    }

    /** The player didn't go to live when it was told to with load [id]. */
    fun onJumpRefused(id: Int) {
        val load = current?.takeIf { it.id == id && !isOver } ?: return
        loadAgain(load, load.play)
    }

    /** The program date on screen for load [id]. */
    fun onPlayhead(
        id: Int,
        epochMillis: Long,
    ) {
        if (current?.id == id) mutablePlayhead.value = Instant.fromEpochMilliseconds(epochMillis)
    }

    /** How far the picture of load [id] is behind the clock. Not for a jump that is still under way. */
    fun onDelay(
        id: Int,
        seconds: Double,
    ) {
        val load = current?.takeIf { it.id == id } ?: return
        // A paused stream falls behind without the player saying so, and an old number would pass for near live.
        if (!load.play || !seconds.isFinite()) return
        load.distance = seconds.seconds
        setDelay(seconds.seconds)
    }

    override suspend fun prepare(
        stream: ResolvedStream,
        start: StartOptions,
    ) {
        currentCoroutineContext().ensureActive()
        if (!closed) start(stream.session, playerAddress(stream.masterUrl), start.play, start.tuning.targetOffset)
    }

    /** Also for the app's player, when the system lets it go on after an interruption. */
    override fun play() {
        val load = current?.takeUnless { isOver } ?: return
        if (load.hasLostItsPlace) loadAgain(load, play = true) else goOn(load)
    }

    /** Once it is back at live. The player starts only when it is there. */
    private fun goOn(load: Load) {
        val jumps = load.hasToJump
        val place = load.placeNearLive
        load.goesOn()
        if (mutableState.value == EngineState.Paused) mutableState.value = EngineState.Buffering
        if (jumps && place != null) {
            load.distance = null
            player?.seekBehindLive(place.toDouble(DurationUnit.SECONDS))
        } else if (jumps) {
            seekToLive()
        }
        player?.play()
    }

    override fun pause() {
        val load = current?.takeUnless { isOver } ?: return
        hold(load)
        player?.pause()
    }

    override fun seekToLive() {
        val load = current ?: return
        load.distance = null
        load.place = null
        if (load.standsSince != null) load.standsSince = timeSource.markNow()
        setDelay(null)
        player?.seekToLive()
    }

    override fun setVariant(variant: Variant?) = Unit

    override fun setSpeed(speed: Float) = Unit

    override fun setAudioOnly(on: Boolean) = Unit

    override fun setLiveTuning(tuning: LiveTuning) = retune { it.target = tuning.targetOffset }

    /**
     * The delay is counted from the stream's own dates. Those can be a minute late for good, as after a lost
     * connection, or the device's clock can be fast. Both show in the age of the newest piece, and no jump makes up
     * for them.
     */
    override fun nearestToLive(
        target: Duration,
        segment: Duration,
    ): Duration {
        val age = current?.ends?.maxOfOrNull { it.age } ?: Duration.ZERO
        return maxOf(target, segment * PIECES_KEPT) + maxOf(ON_ITS_WAY, age + AFTER_NEWEST)
    }

    override fun stop() {
        if (current == null) return
        current = null
        mutableState.value = EngineState.Idle
        mutablePlayhead.value = null
        mutableStats.value = null
        player?.unload()
    }

    /** Stops, lets go of the player and takes nothing more. */
    internal fun close() {
        closed = true
        stop()
        player = null
    }

    private val isOver: Boolean
        get() = mutableState.value.let { it == EngineState.Ended || it is EngineState.Failed }

    private fun start(
        session: PlaybackSession,
        address: String,
        play: Boolean,
        target: Duration?,
        isRepeat: Boolean = false,
    ) {
        val before = current?.takeIf { it.session === session }
        val id = ++lastId
        val load =
            Load(
                id,
                before?.firstId ?: id,
                session,
                address,
                play,
                target,
                before?.piece,
                before?.ends ?: ArrayDeque(),
                isRepeat,
            )
        if (!play) load.stands()
        // All of it first: a player may report from inside the call.
        current = load
        mutableState.value = if (play) EngineState.Buffering else EngineState.Paused
        mutablePlayhead.value = null
        mutableStats.value = null
        player?.load(id, address, play, load.behindLive)
    }

    private val Load.hasLostItsPlace: Boolean
        get() = pausedAt?.let { it.elapsedNow() > keepsItsPlace } == true

    private fun Load.stands() {
        if (pausedAt != null) return
        val now = distance?.plus(stood)
        if (now != null && place.let { it == null || (now - it).absoluteValue >= SAME_PLACE }) place = now
        pausedAt = timeSource.markNow()
        if (standsSince == null) standsSince = pausedAt
    }

    private fun Load.goesOn() {
        distance = distance?.plus(stood)
        play = true
        pausedAt = null
        standsSince = null
    }

    private val Load.stood: Duration get() = standsSince?.elapsedNow() ?: Duration.ZERO

    /** Null when it isn't known, or is too far behind to come back to. */
    private val Load.placeNearLive: Duration?
        get() = place?.takeUnless { isBehindLive(it, target, piece) }?.let { maxOf(it, target ?: it) }

    /** Whether a paused picture has fallen back. One with no known distance was at live. */
    private val Load.hasToJump: Boolean
        get() {
            if (pausedAt == null) return false
            val from = placeNearLive ?: return place != null || stood > (piece ?: USUAL_PIECE)
            return (distance ?: from) + stood - from >= WORTH_A_JUMP
        }

    private fun loadAgain(
        load: Load,
        play: Boolean,
    ) = start(load.session, load.address, play, load.target, isRepeat = true)

    private fun hold(load: Load) {
        load.play = false
        load.stands()
        mutableState.value = EngineState.Paused
        setDelay(null)
    }

    /**
     * The current load, also when it is asked for by an earlier id of its session: the player keeps the old picture
     * until the new load is ready, and that needs its playlists until then.
     */
    private fun loadFor(id: Int): Load? = current?.takeIf { id in it.firstId..it.id }

    private fun onPieces(
        id: Int,
        piece: Duration,
        newest: NewestEnd?,
    ) {
        val load = loadFor(id) ?: return
        // An end that was seen before only gets older: the stream stands still, or another quality lists it too.
        if (newest != null && load.ends.none { it.end == newest.end }) {
            load.ends += newest
            if (load.ends.size > ENDS_KEPT) load.ends.removeFirst()
        }
        if (load.piece != piece) retune { it.piece = piece }
        mutableStats.update { (it ?: NO_STATS).copy(segment = piece) }
    }

    private fun retune(change: (Load) -> Unit) {
        val load = current ?: return
        val before = load.behindLive
        change(load)
        if (load.behindLive != before) player?.setBehindLive(load.behindLive)
    }

    private fun setDelay(delay: Duration?) =
        mutableStats.update { stats ->
            if (stats == null &&
                delay == null
            ) {
                null
            } else {
                (stats ?: NO_STATS).copy(latency = delay)
            }
        }

    private companion object {
        val NO_STATS =
            PlaybackStats(
                width = null,
                height = null,
                frameRate = null,
                codec = null,
                bitrate = null,
                bufferAhead = Duration.ZERO,
                latency = null,
                droppedFrames = 0,
            )
    }
}
