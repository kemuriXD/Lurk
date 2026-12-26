package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.common.isRetryable
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.storage.SettingsStore
import io.github.kemurixd.lurk.playback.AdState
import io.github.kemurixd.lurk.playback.CodecSupport
import io.github.kemurixd.lurk.playback.LiveTuning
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
 *   back-off steps down one segment per steady period without another. When a target first appears after playback
 *   started (Kick) and the player is more than a segment behind it, it jumps to live once.
 * - A decoder failure for AV1 or HEVC turns that codec off for the rest of the process and resolves the stream again.
 *   One for H.264, the last codec, ends in a retryable [Phase.Failed] marked `decoder`.
 * - A network failure shows [Phase.Reconnecting] and resolves the stream again once the network is back, or after a
 *   doubling back-off while online; a resolve that fails for a reason that can pass keeps it reconnecting. Playing
 *   again resets the back-off. A resolve the platform answers with no stream ends in [Phase.Offline] when the
 *   stream was just opened, and in [Phase.Ended] after a few more reconnects when it was being watched. Any other
 *   engine failure, and any other failed resolve, end in [Phase.Failed]. A failure or the end of the stream closes
 *   the session; [resync] or [reload] resolves again.
 * - [stop] (also asked for by [PlayerEngine.stopRequests] and the sleep timer) closes the session, stops the engine
 *   and hides the player.
 *
 * Every command runs on [DispatcherProvider.main], in the order issued, and [state] shows it once that dispatcher has
 * run it. All mutable state is confined to that dispatcher. Each session is opened under a job that the next open, a
 * stop, the stream's end or a failure cancels, and is closed there, so none is left open.
 */
@Suppress("LongParameterList", "TooManyFunctions")
class NowPlaying(
    private val resolver: PlaylistResolver,
    private val engine: PlayerEngine,
    private val settings: SettingsStore,
    private val network: NetworkStatus,
    private val proxy: ProxySettingsSource,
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

    // Read and written on dispatchers.main only.
    private var codecs = codecs
    private var current: Playback? = null
    private var sleepJob: Job? = null

    /** A reconnect waiting for the network or its back-off, and how many have run since playback last played. */
    private var retry: Job? = null
    private var retries = 0

    /** Reconnects spent on a watched stream the platform says is gone; see [onResolveFailed]. */
    private var goneRetries = 0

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
    fun reload() = command { current?.let { start(it.stream, choicesOf(it)) } }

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
                Phase.Ended, is Phase.Failed -> {
                    // A return to the app never starts audio by itself (the stream may have been playing when it
                    // ended or failed); only the viewer's own tap, expanding the mini player, plays it again.
                    start(playback.stream, play = play)
                }

                Phase.Offline -> {
                    // The channel wasn't live: only the viewer's own tap (expanding the mini player) asks again.
                    if (play) start(playback.stream)
                }

                Phase.Reconnecting -> {
                    if (retry != null && network.isOnline.value) retryNow?.invoke()
                    if (live != null && isBehindLive(playback)) engine.seekToLive()
                }

                Phase.Paused -> {
                    resyncPaused(playback, play)
                }

                else -> {
                    if (isBehindLive(playback)) engine.seekToLive()
                }
            }
        }

    /** A paused stream's distance from live is unknown or grows by the second: seek unless it is known to be close. */
    private fun resyncPaused(
        playback: Playback,
        play: Boolean,
    ) {
        if (live == null) return
        if (engine.stats.value?.latency == null || isBehindLive(playback)) engine.seekToLive()
        if (play) {
            playback.play = true
            engine.play()
        }
    }

    fun play() =
        command {
            val playback = live ?: return@command
            playback.play = true
            engine.play()
        }

    /** Also for a reconnect or a decoder fallback after it: the stream comes back paused. */
    fun pause() =
        command {
            val playback = live ?: return@command
            playback.play = false
            engine.pause()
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
            applyTuning(playback)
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

    /** Runs [block] on the main dispatcher, after every command issued before it. */
    private fun command(block: () -> Unit) {
        scope.launch(dispatchers.main) { block() }
    }

    /**
     * Resolves [stream] afresh. With [keep], the viewer's choices carry over instead of the settings' defaults. A
     * [reconnecting] start keeps showing [Phase.Reconnecting] until the engine plays, and keeps the back-off count;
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
            retries = 0
            goneRetries = 0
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
        mutableState.update {
            it.copy(
                stream = stream,
                phase = if (reconnecting) Phase.Reconnecting else Phase.Resolving,
                adState = AdState.None,
                proxyStatus = ProxyStatus.NotUsed,
                variants = emptyList(),
                variant = null,
            )
        }
        playback.scope.launch { resolveAndPrepare(playback) }
    }

    /**
     * While reconnecting, a resolve that can work later (offline, a timeout) keeps trying. A channel the platform has
     * no stream for is [Phase.Offline] unless it was watched (played since it was opened, across reconnects): a
     * watched stream that drops gets [GONE_RETRIES] more reconnects (an encoder drop looks the same for a while) and
     * then [Phase.Ended]. Anything else fails.
     */
    private fun onResolveFailed(
        playback: Playback,
        error: LurkError,
    ) {
        val gone = error == LurkError.NotFound
        when {
            playback.reconnecting && error.isRetryable -> {
                reconnectLater(playback)
            }

            playback.watched && gone && goneRetries < GONE_RETRIES -> {
                goneRetries++
                reconnectLater(playback)
            }

            playback.watched && gone -> {
                setPhase(Phase.Ended)
            }

            gone -> {
                setPhase(Phase.Offline)
            }

            else -> {
                setPhase(Phase.Failed(error))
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
        val resolved =
            when (val outcome = resolver.resolve(playback.stream.channel, prefs, playback.scope)) {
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
        val tuning = tuningFor(playback, resolved)
        playback.applied = tuning
        playback.preparing.withLock {
            engine.prepare(resolved, playback.startOptions(variant, audioOnly, speed, tuning, playback.play))
        }
        followEngine(playback)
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
        playback.scope.launch { session.adState.collect { ad -> mutableState.update { it.copy(adState = ad) } } }
        playback.scope.launch {
            session.proxyStatus.collect { status -> mutableState.update { it.copy(proxyStatus = status) } }
        }
        playback.scope.launch {
            session.typicalSegment.collect {
                playback.segment = it
                applyTuning(playback)
            }
        }
    }

    /** Started after [PlayerEngine.prepare], so no state left from the previous stream is read. */
    private fun followEngine(playback: Playback) {
        playback.scope.launch { engine.state.collect { onEngineState(playback, it) } }
        // Until this stream has played, the stats may still be the previous stream's: their segment isn't taken.
        playback.scope.launch {
            engine.stats.collect { stats ->
                if (playback.hasPlayed) stats?.segment?.let { onEngineSegment(playback, it) }
            }
        }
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
        val tuning = playback.applied ?: tuningFor(playback, resolved)
        // A paused stream stays paused on the new route.
        val play = playback.play && s.phase != Phase.Paused
        engine.prepare(resolved, playback.startOptions(s.variant, s.audioOnly, s.speed, tuning, play))
    }

    private fun onEngineState(
        playback: Playback,
        engineState: EngineState,
    ) {
        if (engineState != EngineState.Buffering) {
            playback.rebuffer?.cancel()
            playback.rebuffer = null
        }
        when (engineState) {
            // Only seen before a prepare: nothing to show.
            EngineState.Idle -> {
                return
            }

            EngineState.Buffering -> {
                onBuffering(playback)
            }

            EngineState.Playing -> {
                playback.hasPlayed = true
                playback.watched = true
                playback.reconnecting = false
                retries = 0
                goneRetries = 0
                setPhase(Phase.Playing)
                engine.stats.value
                    ?.segment
                    ?.let { onEngineSegment(playback, it) }
            }

            EngineState.Paused -> {
                // Whoever paused (the viewer, unplugged headphones, a lost audio focus, a refused foreground start),
                // the play intent ends here, so a later reconnect or fallback comes back paused. A transient focus
                // loss keeps the engine playing and never gets here.
                playback.play = false
                setPhase(Phase.Paused)
            }

            EngineState.Ended -> {
                finish(playback, Phase.Ended)
            }

            is EngineState.Failed -> {
                onFailure(playback, engineState.error)
            }
        }
    }

    /**
     * A rebuffer after playback started shows the spinner. It turns into [Phase.Reconnecting] once it lasts
     * [REBUFFER_GRACE], or at once while the network is down, so a short stall or a reload never says the stream
     * was interrupted.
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
                playback.rebuffer =
                    playback.scope.launch {
                        withTimeoutOrNull(REBUFFER_GRACE) { network.isOnline.first { !it } }
                        setPhase(Phase.Reconnecting)
                    }
            }
        }
    }

    private fun onFailure(
        playback: Playback,
        error: EngineError,
    ) {
        val fallback = (error as? EngineError.Decoder)?.let { codecs.without(it.codec) }
        when {
            fallback != null -> {
                codecs = fallback
                start(playback.stream, choicesOf(playback), play = playback.play)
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
        val choices = choicesOf(playback)
        val play = playback.play
        val watched = playback.watched
        finish(playback, Phase.Reconnecting)
        val wait = minOf(RETRY_FIRST * (1 shl minOf(retries, RETRY_DOUBLINGS)), RETRY_MAX)
        retries++
        retry?.cancel()
        retryNow = { start(playback.stream, choices, reconnecting = true, play = play, watched = watched) }
        retry =
            scope.launch(dispatchers.main) {
                if (network.isOnline.value) delay(wait) else network.isOnline.first { it }
                retry = null
                start(playback.stream, choices, reconnecting = true, play = play, watched = watched)
            }
    }

    private fun onStall(playback: Playback) {
        playback.backoff.onStall()
        applyTuning(playback)
        playback.stepDown?.cancel()
        playback.stepDown =
            playback.scope.launch {
                while (true) {
                    val wait = playback.backoff.untilNextStep() ?: break
                    delay(wait)
                    applyTuning(playback)
                }
            }
    }

    /** Kick's segment length is only known to the engine: the session never reads its playlists. */
    private fun onEngineSegment(
        playback: Playback,
        segment: Duration,
    ) {
        if (playback.segment != null) return
        playback.segment = segment
        applyTuning(playback)
    }

    private fun applyTuning(playback: Playback) {
        val resolved = playback.resolved ?: return
        val tuning = tuningFor(playback, resolved)
        if (tuning == playback.applied) return
        val hadTarget = playback.applied?.targetOffset != null
        playback.applied = tuning
        engine.setLiveTuning(tuning)
        // The first target arrives after playback started at the playlist's own offset, which can be far further
        // back than catch-up at a few percent closes in minutes: jump there once instead.
        if (!hadTarget && tuning.targetOffset != null && isBehindLive(playback)) engine.seekToLive()
    }

    private fun tuningFor(
        playback: Playback,
        resolved: ResolvedStream,
    ): LiveTuning = playback.tuningFor(resolved, mutableState.value.lowLatency)

    private fun isBehindLive(playback: Playback): Boolean = playback.isBehindLive(engine.stats.value?.latency)

    /**
     * What the viewer has picked for [playback]. Before it resolved, the state holds no choices of its own yet, so
     * those it was started with carry over (null: the settings' defaults).
     */
    private fun choicesOf(playback: Playback): Choices? {
        if (playback.resolved == null) return playback.keep
        val now = mutableState.value
        return Choices(now.variant, now.speed, now.audioOnly, now.lowLatency)
    }

    private fun setPhase(phase: Phase) = mutableState.update { it.copy(phase = phase) }

    /** Ends [playback] in [phase]: its session closes, but the stream stays so [resync] can resolve it again. */
    private fun finish(
        playback: Playback,
        phase: Phase,
    ) {
        close(playback)
        mutableState.update { it.copy(phase = phase, adState = AdState.None) }
    }

    private fun stopNow() {
        retry?.cancel()
        retry = null
        retryNow = null
        retries = 0
        goneRetries = 0
        teardown()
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
        playback.job.cancel()
        playback.resolved?.session?.close()
    }

    internal companion object {
        /**
         * How many more reconnects a watched stream gets once the platform says it has no stream (an encoder drop
         * looks like that for a while) before it ends.
         */
        const val GONE_RETRIES = 2

        /** How long a rebuffer shows only the spinner before it says the stream was interrupted. */
        val REBUFFER_GRACE = 3.seconds

        val RETRY_FIRST = 1.seconds
        val RETRY_MAX = 30.seconds
        const val RETRY_DOUBLINGS = 5
    }
}
