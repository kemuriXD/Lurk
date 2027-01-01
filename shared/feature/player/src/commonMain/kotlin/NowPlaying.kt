package io.github.kemurixd.lurk.feature.player

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.common.getOrNull
import io.github.kemurixd.lurk.core.common.isRetryable
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.storage.SettingsStore
import io.github.kemurixd.lurk.playback.AdState
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.LowLatencyPolicy
import io.github.kemurixd.lurk.playback.PlaybackEvent
import io.github.kemurixd.lurk.playback.PlaybackPrefs
import io.github.kemurixd.lurk.playback.PlaybackSession
import io.github.kemurixd.lurk.playback.PlaylistResolver
import io.github.kemurixd.lurk.playback.ProxyStatus
import io.github.kemurixd.lurk.playback.QualityPreference
import io.github.kemurixd.lurk.playback.QualitySelector
import io.github.kemurixd.lurk.playback.ResolvedStream
import io.github.kemurixd.lurk.playback.Variant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The one stream the app plays. An app-wide holder, not a view model: it owns the [ResolvedStream] and its
 * [PlaybackSession], drives the [PlayerEngine] and holds the [PlayerHostState], so playback outlives screens.
 *
 * - [open] cancels a resolve in flight, closes the previous session and stops the engine before it resolves the new
 *   stream, so the latest open always wins. The quality default (Wi-Fi or mobile, by [NetworkStatus.isMetered]), the
 *   speed, the catch-up cap and the buffer profile are read from settings once per open.
 * - The live target follows the segment length (the session's for Twitch, taken as 2 s until it is known; the
 *   engine's for Kick), the low-latency toggle and a [StallBackoff] that lives as long as one open. After a stall the
 *   back-off steps down one segment per steady period without another. When a target first appears after the stream
 *   was prepared (Kick) and the player is more than a segment behind it, it jumps to live once, before the first
 *   picture if it can.
 * - A decoder failure for AV1 or HEVC turns that codec off for the rest of the process and resolves the stream again.
 *   One for H.264, the last codec, ends in a retryable [Phase.Failed] marked `decoder`.
 * - A network failure shows [Phase.Reconnecting] and resolves the stream again once the network is back, or after a
 *   doubling back-off while online; a resolve that fails for a reason that can pass keeps it reconnecting. So does any
 *   such resolve without a network, also the first one. Playing again resets the back-off.
 * - A stream that should play and shows no picture is resolved again too: after [STUCK_FIRST], and then after waits
 *   that double up to [STUCK_MAX] until there is one. After [STUCK_TRIES] reloads without any it is [Phase.Failed].
 *   While offline it waits for the network instead, for as long as that takes, and has all its tries again after it.
 *   The wait belongs to one playback, and every way to resolve again closes that first, so two reloads never overlap.
 * - The end of the stream, or a watched stream the platform has no playlist for, needs a no from [LiveCheck] before it
 *   is [Phase.Ended]. Any other answer, or none, reconnects, at most [END_TRIES] times without a steady minute in
 *   between, and then it is [Phase.Failed]. A stream that was never watched and has no playlist is [Phase.Offline].
 * - Any other engine failure, and any other failed resolve, end in [Phase.Failed]. A failure or the end of the stream
 *   closes the session; [resync] or [reload] resolves again.
 * - A pause counts at once, whatever the stream is doing: every reload after it comes back paused.
 * - [stop] (also asked for by [PlayerEngine.stopRequests] and the sleep timer) closes the session, stops the engine
 *   and hides the player.
 *
 * Every command runs on [DispatcherProvider.main], in the order issued, and [state] shows it once that dispatcher has
 * run it. All mutable state is confined to that dispatcher. Each session is opened under a job that the next open, a
 * stop, the stream's end or a failure cancels, and is closed there, so none is left open.
 *
 * Hidden from Swift: the code generated for it can't take a [LiveCheck], and it only needs what [WatchViewModel] makes
 * of this.
 */
@OptIn(ExperimentalObjCRefinement::class)
@HiddenFromObjC
@Suppress("LongParameterList", "TooManyFunctions")
class NowPlaying(
    private val resolver: PlaylistResolver,
    private val engine: PlayerEngine,
    private val settings: SettingsStore,
    private val network: NetworkStatus,
    private val proxy: ProxySettingsSource,
    private val liveCheck: LiveCheck,
    codecs: CodecSupport,
    private val dispatchers: DispatcherProvider,
    private val timeSource: TimeSource.WithComparableMarks,
    private val clock: Clock,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(NowPlayingState())
    val state: StateFlow<NowPlayingState> = mutableState.asStateFlow()

    /** The engine's stats line, read-only. Host-free: no URL, host or header. Null while nothing plays. */
    val stats: StateFlow<PlaybackStats?> = engine.stats

    private val distance = LiveDistance(engine) { mutableState.value.lowLatency }

    /**
     * Whether the picture has fallen more than one segment behind the live target by itself, so "Back to live" makes
     * sense. Never while it is paused or on its way to live: Play goes there without being asked.
     */
    val behindLive: StateFlow<Boolean> = distance.behind

    /** What is on screen and how new the stream is, for what has to keep in step with it. */
    val pictureClock = PictureClock(engine)

    // Read and written on dispatchers.main only.
    private var codecs = codecs
    private var current: Playback? = null
    private var sleepJob: Job? = null

    /** A reconnect waiting for the live check, the network or its back-off, and how many have run since it played. */
    private var retry: Job? = null
    private var retries = 0

    /** Reloads for want of a picture since the last one, or since the network was away. */
    private var stuckReloads = 0

    /** Reconnects spent on a stream that seems over; see [askIfLive]. */
    private var endTries = 0

    /** Runs the pending reconnect at once; null when none is pending. */
    private var retryNow: (() -> Unit)? = null

    init {
        scope.launch(dispatchers.main) { engine.stopRequests.collect { stopNow() } }
    }

    /**
     * Replaces whatever plays with [stream] and shows the full player. Without [play] the stream is prepared paused
     * until [play] is called: a page restored after process death must not start audio by itself.
     */
    fun open(
        stream: Stream,
        play: Boolean = true,
    ) = command {
        start(stream, play = play)
        mutableState.update { it.copy(host = PlayerHostState.Expanded) }
    }

    fun stop() = command { stopNow() }

    /** Resolves the current stream again, with a fresh session, keeping the viewer's choices. */
    fun reload() = command { current?.let { start(it.stream, choicesOf(it), watched = it.watched) } }

    /**
     * Brings playback back to live after the player was away (Mini, PiP, background): after an end or a failure it
     * resolves again; while reconnecting and online it retries at once; otherwise, when the engine is more than one
     * segment behind the live target, it seeks to live. Paused playback seeks to live unless its distance from live is
     * known and within a segment of the target.
     *
     * [play] is for the viewer's own tap (expanding the mini player): a paused stream plays again. A return to the app
     * or from picture-in-picture leaves it paused, since the pause may have been the system's (headphones unplugged,
     * audio focus lost) and a return must never start audio by itself.
     */
    fun resync(play: Boolean = false) =
        command {
            val playback = current ?: return@command
            when (mutableState.value.phase) {
                Phase.Ended, is Phase.Failed -> resyncOver(playback, play)

                // The channel wasn't live: only the viewer's own tap (expanding the mini player) asks again.
                Phase.Offline -> if (play) start(playback.stream)

                Phase.Paused -> resyncPaused(playback, play)

                else -> resyncComing(playback, play)
            }
        }

    /**
     * A return to the app never starts audio by itself (the stream may have been playing when it ended or failed);
     * only the viewer's own tap, expanding the mini player, plays it again.
     */
    private fun resyncOver(
        playback: Playback,
        play: Boolean,
    ) {
        // Once the service has said it is over, the next broadcast is a new one.
        val watched = playback.watched && mutableState.value.phase != Phase.Ended
        start(playback.stream, play = play, watched = watched)
    }

    private fun resyncComing(
        playback: Playback,
        play: Boolean,
    ) {
        if (play && !playback.play) startPlaying(playback)
        if (live != null && distance.isBehind(playback)) distance.jumpToLive(playback)
        if (network.isOnline.value) retryNow?.invoke()
    }

    /** A paused stream's distance from live is unknown or grows by the second: seek unless it is known to be close. */
    private fun resyncPaused(
        playback: Playback,
        play: Boolean,
    ) {
        if (live == null) return
        if (engine.stats.value?.latency == null || distance.isBehind(playback)) distance.jumpToLive(playback)
        if (play) startPlaying(playback)
    }

    fun play() = command { playNow() }

    /** Also for whatever is still to come: a resolve in flight, a reconnect or a decoder fallback stays paused. */
    fun pause() = command { pauseNow() }

    /** Which of the two it is shows only once the commands before it are done, so two in one moment undo each other. */
    fun playPause() = command { if (state.value.paused) playNow() else pauseNow() }

    private fun playNow() {
        coming?.let(::startPlaying)
    }

    private fun pauseNow() {
        val playback = coming ?: return
        setPlay(playback, false)
        stopWaiting(playback)
        if (live == null) return
        playback.enginePaused = engine.state.value == EngineState.Paused
        engine.pause()
    }

    /** A playback without a session only takes note: it reads [Playback.play] when it starts. */
    private fun startPlaying(playback: Playback) {
        setPlay(playback, true)
        if (live == null) return
        engine.play()
        when (val now = engine.state.value) {
            // Still in its first prepare.
            EngineState.Idle -> waitForPicture(playback)

            // The state won't be reported again.
            EngineState.Buffering -> onEngineState(playback, now)

            else -> Unit
        }
    }

    private fun setPlay(
        playback: Playback,
        play: Boolean,
    ) {
        playback.play = play
        mutableState.update { it.copy(paused = !play) }
        if (!play) distance.awaitLive(playback)
    }

    /** Null is Auto. */
    fun selectVariant(v: Variant?) =
        command {
            if (live == null) return@command
            engine.setVariant(v)
            mutableState.update { it.copy(variant = v) }
        }

    fun setSpeed(s: Float) =
        command {
            if (live == null) return@command
            engine.setSpeed(s)
            mutableState.update { it.copy(speed = s) }
        }

    fun setAudioOnly(on: Boolean) =
        command {
            if (live == null) return@command
            engine.setAudioOnly(on)
            mutableState.update { it.copy(audioOnly = on) }
        }

    /** For the current stream only: the next open starts from the setting again. */
    fun setLowLatency(on: Boolean) =
        command {
            val playback = live ?: return@command
            mutableState.update { it.copy(lowLatency = on) }
            distance.applyTuning(playback)
        }

    /** Stops playback [d] from now; null cancels the timer. */
    fun setSleepTimer(d: Duration?) =
        command {
            sleepJob?.cancel()
            sleepJob =
                d?.let {
                    scope.launch(dispatchers.main) {
                        delay(it)
                        stopNow()
                    }
                }
            mutableState.update { state -> state.copy(sleepAt = d?.let { clock.now() + it }) }
        }

    fun setHost(h: PlayerHostState) = command { mutableState.update { it.copy(host = h) } }

    /** The current playback while it has a session: resolved, and neither ended nor failed. */
    private val live: Playback? get() = current?.takeIf { it.resolved != null && !it.closed }

    /** The current playback unless it is over: playing, or on its way. */
    private val coming: Playback?
        get() =
            current?.takeIf {
                when (mutableState.value.phase) {
                    Phase.Ended, Phase.Offline, is Phase.Failed -> false
                    else -> true
                }
            }

    /** Runs [block] on the main dispatcher, after every command issued before it. */
    private fun command(block: () -> Unit) {
        scope.launch(dispatchers.main) { block() }
    }

    /**
     * Resolves [stream] afresh. With [keep], the viewer's choices carry over instead of the settings' defaults. A
     * [reconnecting] start keeps showing [Phase.Reconnecting] until the engine plays, and keeps the counts of tries;
     * [watched] carries over whether the stream had played before the reconnect.
     */
    private fun start(
        stream: Stream,
        keep: Choices? = null,
        reconnecting: Boolean = false,
        play: Boolean = true,
        watched: Boolean = false,
    ) {
        retry?.cancel()
        retry = null
        retryNow = null
        if (!reconnecting) {
            forgetTries()
        }
        teardown()
        engine.stop()
        val job = SupervisorJob(scope.coroutineContext[Job])
        val playback =
            Playback(stream, keep, job, CoroutineScope(scope.coroutineContext + job + dispatchers.main), timeSource)
        playback.reconnecting = reconnecting
        playback.play = play
        playback.watched = watched
        current = playback
        pictureClock.begin(stream.channel)
        mutableState.update {
            it.copy(
                stream = stream,
                phase = if (reconnecting) Phase.Reconnecting else Phase.Resolving,
                paused = !play,
                started = false,
                adState = AdState.None,
                proxyStatus = ProxyStatus.NotUsed,
                variants = emptyList(),
                variant = null,
            )
        }
        playback.scope.launch { bringUp(playback) }
    }

    /** A bug below must not leave the player waiting for good. */
    private suspend fun bringUp(playback: Playback) {
        try {
            resolveAndPrepare(playback)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            // Only the type: messages can carry addresses.
            Logger.withTag("NowPlaying").w { "Opening a stream failed unexpectedly: ${e::class.simpleName}" }
            if (!playback.closed) finish(playback, Phase.Failed(LurkError.Unexpected))
        }
    }

    private fun forgetTries() {
        retries = 0
        stuckReloads = 0
        endTries = 0
    }

    /**
     * While reconnecting or without a network, a resolve that can work later (offline, a timeout) keeps trying. A
     * channel the platform has no stream for is [Phase.Offline] unless it was watched (played since it was opened,
     * across reconnects): an encoder drop looks the same for a while, so the service is asked. Anything else fails.
     */
    private fun onResolveFailed(
        playback: Playback,
        error: LurkError,
    ) {
        val gone = error == LurkError.NotFound
        when {
            error.isRetryable && (playback.reconnecting || !network.isOnline.value) -> {
                reconnectLater(playback)
            }

            playback.watched && gone -> {
                askIfLive(playback)
            }

            gone -> {
                finish(playback, Phase.Offline)
            }

            else -> {
                finish(playback, Phase.Failed(error))
            }
        }
    }

    /**
     * Ends [playback], which seems over, and asks the service. Only a no is [Phase.Ended]; otherwise it reconnects
     * while there are tries left.
     */
    private fun askIfLive(playback: Playback) {
        finish(playback, Phase.Reconnecting)
        retry?.cancel()
        retryNow = null
        retry =
            scope.launch(dispatchers.main) {
                val live =
                    withTimeoutOrNull(LIVE_CHECK_LIMIT) { liveCheck.isLive(playback.stream.channel) }?.getOrNull()
                retry = null
                when {
                    live == false -> {
                        setPhase(Phase.Ended)
                    }

                    endTries < END_TRIES -> {
                        endTries++
                        reconnectLater(playback)
                    }

                    else -> {
                        setPhase(Phase.Failed(LurkError.Unexpected))
                    }
                }
            }
    }

    private suspend fun resolveAndPrepare(playback: Playback) {
        val s = settings.settings.first()
        val quality = (if (network.isMetered.value) s.qualityMobile else s.qualityWifi).toQualityPreference()
        playback.profile = s.bufferProfile.toBufferProfile()
        playback.catchUpCap = s.catchUpCap.coerceIn(1f, LowLatencyPolicy.MAX_SPEED)
        val prefs = PlaybackPrefs(quality, s.lowLatency, proxy.settings().value, codecs)
        // The session runs under the playback's job, so cancelling the playback cancels the session's work too.
        val outcome = resolver.resolve(playback.stream.channel, prefs, playback.scope)
        // Not every wait below can be cancelled, and by now another stream may be playing.
        if (playback.closed) {
            outcome.getOrNull()?.session?.close()
            return
        }
        val resolved =
            when (outcome) {
                is Outcome.Failure -> {
                    onResolveFailed(playback, outcome.error)
                    return
                }

                is Outcome.Success -> {
                    outcome.value
                }
            }
        playback.resolved = resolved
        val session = resolved.session
        val keep = playback.keep
        val variant =
            if (keep == null) {
                QualitySelector.initial(resolved.variants, quality)
            } else {
                keep.variant?.let { resolved.variants.like(it) ?: QualitySelector.initial(resolved.variants, quality) }
            }
        val audioOnly = keep?.audioOnly ?: (quality == QualityPreference.AudioOnly)
        val speed = keep?.speed ?: s.defaultSpeed
        mutableState.update {
            it.copy(
                phase = if (playback.reconnecting) Phase.Reconnecting else Phase.Buffering,
                variants = resolved.variants,
                variant = variant,
                audioOnly = audioOnly,
                speed = speed,
                lowLatency = keep?.lowLatency ?: s.lowLatency,
                adState = session.adState.value,
                proxyStatus = session.proxyStatus.value,
            )
        }
        followSession(playback, session)
        val tuning = playback.tuningFor(resolved, mutableState.value.lowLatency)
        playback.applied = tuning
        if (playback.play) waitForPicture(playback)
        playback.preparing.withLock {
            prepare(playback, resolved) { play -> playback.startOptions(variant, audioOnly, speed, tuning, play) }
        }
        followEngine(playback)
    }

    /** The viewer may pause or play while the engine still prepares, so it is told again once it has the stream. */
    private suspend fun prepare(
        playback: Playback,
        resolved: ResolvedStream,
        options: (play: Boolean) -> StartOptions,
    ) {
        val play = playback.play
        engine.prepare(resolved, options(play))
        if (playback.closed || playback.play == play) return
        if (playback.play) engine.play() else engine.pause()
    }

    private fun followSession(
        playback: Playback,
        session: PlaybackSession,
    ) {
        // Events are not replayed, so this subscribes before the engine can load anything.
        playback.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            session.events.collect { event ->
                when (event) {
                    is PlaybackEvent.Reload -> reprepare(playback, event.masterUrl)
                }
            }
        }
        pictureClock.follow(playback, session)
        playback.scope.launch { session.adState.collect { ad -> mutableState.update { it.copy(adState = ad) } } }
        playback.scope.launch {
            session.proxyStatus.collect { status -> mutableState.update { it.copy(proxyStatus = status) } }
        }
        playback.scope.launch {
            session.typicalSegment.collect {
                distance.onSessionSegment(playback, it)
            }
        }
    }

    /** Started after [PlayerEngine.prepare], so no state left from the previous stream is read. */
    private fun followEngine(playback: Playback) {
        distance.onPrepared(playback)
        pictureClock.follow(playback)
        playback.scope.launch { engine.state.collect { onEngineState(playback, it) } }
        playback.scope.launch { engine.stats.collect { distance.onStats(playback) } }
        playback.scope.launch { engine.stalls.collect { onStall(playback) } }
        playback.scope.launch { engine.playhead.collect { playback.resolved?.session?.reportPlayhead(it) } }
    }

    /**
     * The session moved to a new route or grant: the same stream and options, from the new master. It waits for a
     * prepare still running, so two never overlap, and reads the options once that one is done.
     */
    private suspend fun reprepare(
        playback: Playback,
        masterUrl: String,
    ) = playback.preparing.withLock {
        val resolved = playback.resolved?.copy(masterUrl = masterUrl) ?: return@withLock
        playback.resolved = resolved
        val s = mutableState.value
        val tuning = playback.applied ?: playback.tuningFor(resolved, mutableState.value.lowLatency)
        // A paused stream stays paused on the new route.
        prepare(playback, resolved) { play -> playback.startOptions(s.variant, s.audioOnly, s.speed, tuning, play) }
    }

    private fun onEngineState(
        playback: Playback,
        engineState: EngineState,
    ) {
        if (engineState != EngineState.Buffering) stopWaiting(playback)
        when (engineState) {
            // Only seen before a prepare: nothing to show.
            EngineState.Idle -> {
                return
            }

            EngineState.Buffering -> {
                if (playback.enginePaused) playback.moving = true
                onBuffering(playback)
                if (playback.play) waitForPicture(playback)
            }

            EngineState.Playing -> {
                playback.onPicture()
                playback.watched = true
                playback.reconnecting = false
                playback.moving = false
                retries = 0
                stuckReloads = 0
                // Started from the system's own controls. Without a pause before it, it may be an old report that
                // crossed a pause on its way.
                if (playback.enginePaused) setPlay(playback, true)
                playback.enginePaused = false
                mutableState.update { it.copy(phase = Phase.Playing, started = true) }
                distance.onStats(playback)
            }

            EngineState.Paused -> {
                // Whoever paused (the viewer, unplugged headphones, a lost audio focus, a refused foreground start),
                // the play intent ends here, so a later reconnect or fallback comes back paused. A transient focus
                // loss keeps the engine playing and never gets here.
                playback.enginePaused = true
                setPlay(playback, false)
                setPhase(Phase.Paused)
            }

            EngineState.Ended -> {
                askIfLive(playback)
            }

            is EngineState.Failed -> {
                onFailure(playback, engineState.error)
            }
        }
    }

    /**
     * A rebuffer after playback started shows the spinner. It turns into [Phase.Reconnecting] once it lasts
     * [REBUFFER_GRACE], or at once while the network is down, so a short stall or a reload never says the stream
     * was interrupted. Nor does the wait after a jump to live or a pause, which is the app's own doing: a new load
     * comes to its rescue if it doesn't end (see [waitForPicture]).
     */
    private fun onBuffering(playback: Playback) {
        when {
            playback.reconnecting -> {
                setPhase(Phase.Reconnecting)
            }

            !playback.hasPlayed -> {
                setPhase(Phase.Buffering)
            }

            !network.isOnline.value -> {
                setPhase(Phase.Reconnecting)
            }

            else -> {
                setPhase(Phase.Buffering)
                if (playback.rebuffer?.isActive == true) return
                val grace = if (playback.moving) Duration.INFINITE else REBUFFER_GRACE
                playback.rebuffer =
                    playback.scope.launch {
                        withTimeoutOrNull(grace) { network.isOnline.first { !it } }
                        setPhase(Phase.Reconnecting)
                    }
            }
        }
    }

    /** A real one, also when it comes while the player is still on its way to another place. */
    private fun onStall(playback: Playback) {
        distance.onStall(playback)
        if (!playback.moving) return
        playback.moving = false
        if (playback.rebuffer?.isActive != true) return
        playback.rebuffer?.cancel()
        playback.rebuffer = null
        onBuffering(playback)
    }

    /**
     * Resolves the stream again if no picture has come by then, or gives up after [STUCK_TRIES] of those. A wait that
     * is already running goes on, whatever the engine reports in between, and lasts until the network is there.
     */
    private fun waitForPicture(playback: Playback) {
        if (playback.stuck?.isActive == true) return
        val wait = minOf(STUCK_FIRST * (1 shl minOf(stuckReloads, STUCK_DOUBLINGS)), STUCK_MAX)
        playback.stuck =
            playback.scope.launch {
                delay(wait)
                if (!network.isOnline.value) {
                    setPhase(Phase.Reconnecting)
                    network.isOnline.first { it }
                    stuckReloads = 0
                }
                // A state that has not been collected yet decides for itself.
                val now = engine.state.value
                if (now != EngineState.Idle && now != EngineState.Buffering) return@launch
                if (stuckReloads >= STUCK_TRIES) {
                    finish(playback, Phase.Failed(LurkError.Unexpected))
                } else {
                    stuckReloads++
                    startAgain(playback)
                }
            }
    }

    /** Ends the waits for a picture: there is one, or nobody wants one. */
    private fun stopWaiting(playback: Playback) {
        playback.rebuffer?.cancel()
        playback.rebuffer = null
        playback.stuck?.cancel()
        playback.stuck = null
    }

    private fun onFailure(
        playback: Playback,
        error: EngineError,
    ) {
        val fallback = (error as? EngineError.Decoder)?.let { codecs.without(it.codec) }
        when {
            fallback != null -> {
                codecs = fallback
                startAgain(playback, reconnecting = playback.reconnecting)
            }

            error == EngineError.Network -> {
                reconnectLater(playback)
            }

            error is EngineError.Decoder -> {
                finish(playback, Phase.Failed(LurkError.Unexpected, decoder = true))
            }

            else -> {
                finish(playback, Phase.Failed(error.toLurkError()))
            }
        }
    }

    /**
     * Ends [playback] in [Phase.Reconnecting] and resolves it again with the viewer's choices: as soon as the network
     * is back when it is offline, and otherwise after a back-off that doubles from [RETRY_FIRST] up to [RETRY_MAX].
     */
    private fun reconnectLater(playback: Playback) {
        finish(playback, Phase.Reconnecting)
        val wait = minOf(RETRY_FIRST * (1 shl minOf(retries, RETRY_DOUBLINGS)), RETRY_MAX)
        retries++
        retry?.cancel()
        retryNow = { startAgain(playback) }
        retry =
            scope.launch(dispatchers.main) {
                if (network.isOnline.value) {
                    delay(wait)
                } else {
                    network.isOnline.first { it }
                    stuckReloads = 0
                }
                retry = null
                startAgain(playback)
            }
    }

    /** Resolves [playback]'s stream afresh with what the viewer has picked, paused if it is paused by now. */
    private fun startAgain(
        playback: Playback,
        reconnecting: Boolean = true,
    ) = start(
        playback.stream,
        choicesOf(playback),
        reconnecting = reconnecting,
        play = playback.play,
        watched = playback.watched,
    )

    /**
     * What the viewer has picked for [playback]. Before it resolved, the state holds no choices of its own yet, so
     * those it was started with carry over (null: the settings' defaults).
     */
    private fun choicesOf(playback: Playback): Choices? {
        if (playback.resolved == null) return playback.keep
        val now = mutableState.value
        return Choices(now.variant, now.speed, now.audioOnly, now.lowLatency)
    }

    private fun setPhase(phase: Phase) {
        pictureClock.onPhase(phase)
        mutableState.update { it.copy(phase = phase) }
    }

    /** Ends [playback] in [phase]: its session closes, but the stream stays so [resync] can resolve it again. */
    private fun finish(
        playback: Playback,
        phase: Phase,
    ) {
        close(playback)
        pictureClock.onPhase(phase)
        mutableState.update { it.copy(phase = phase, adState = AdState.None) }
    }

    private fun stopNow() {
        retry?.cancel()
        retry = null
        retryNow = null
        forgetTries()
        teardown()
        pictureClock.end()
        engine.stop()
        sleepJob?.cancel()
        sleepJob = null
        mutableState.value = NowPlayingState(host = PlayerHostState.Hidden)
    }

    private fun teardown() {
        current?.let(::close)
        current = null
    }

    private fun close(playback: Playback) {
        if (playback.closed) return
        playback.closed = true
        if (playback.hasPlayedFor(STEADY)) endTries = 0
        distance.reset()
        playback.job.cancel()
        pictureClock.stand()
        playback.resolved?.session?.close()
    }

    internal companion object {
        /** How many reconnects a stream that seems over gets while the service doesn't say so. */
        const val END_TRIES = 3

        /**
         * A stream that has played this long gets all its tries back. A glimpse is not enough: what is left of a
         * stream that is over can play for a moment after every reconnect.
         */
        val STEADY = 60.seconds

        /** A question that takes longer than this has no answer. */
        val LIVE_CHECK_LIMIT = 10.seconds

        val STUCK_FIRST = 10.seconds
        val STUCK_MAX = 60.seconds
        const val STUCK_DOUBLINGS = 3
        const val STUCK_TRIES = 5

        /** How long a rebuffer shows only the spinner before it says the stream was interrupted. */
        val REBUFFER_GRACE = 3.seconds

        val RETRY_FIRST = 1.seconds
        val RETRY_MAX = 30.seconds
        const val RETRY_DOUBLINGS = 5
    }
}
