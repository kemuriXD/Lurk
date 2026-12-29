package io.github.kemurixd.lurk.feature.testing

import io.github.kemurixd.lurk.feature.player.EngineState
import io.github.kemurixd.lurk.feature.player.PlaybackStats
import io.github.kemurixd.lurk.feature.player.PlayerEngine
import io.github.kemurixd.lurk.feature.player.StartOptions
import io.github.kemurixd.lurk.playback.LiveTuning
import io.github.kemurixd.lurk.playback.ResolvedStream
import io.github.kemurixd.lurk.playback.Variant
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * A [PlayerEngine] that records every call. Tests drive it with [emit], [stall], [showPlayhead], [requestStop] and
 * [stats]. Like the real engine, [prepare] moves [state] to Buffering and [stop] to Idle.
 *
 * The records are plain lists, meant for single-threaded `runTest` use. The event flows are not replayed: an event
 * reaches only the collectors already there. It has one function per engine call plus the test drivers, hence the
 * suppression.
 */
@Suppress("TooManyFunctions")
class FakePlayerEngine : PlayerEngine {
    data class Prepared(
        val stream: ResolvedStream,
        val start: StartOptions,
    )

    val prepared = mutableListOf<Prepared>()
    val liveTunings = mutableListOf<LiveTuning>()

    /** The tuning in effect: the last prepare's, or a later [setLiveTuning]. */
    var tuning: LiveTuning? = null
        private set
    val variants = mutableListOf<Variant?>()
    val speeds = mutableListOf<Float>()
    val audioOnly = mutableListOf<Boolean>()
    var playCalls = 0
        private set
    var pauseCalls = 0
        private set
    var seekToLiveCalls = 0
        private set
    var stopCalls = 0
        private set

    /** The stream of the last [prepare] to start. */
    val current: ResolvedStream get() = prepared.last().stream

    /** Runs inside each [prepare] after it is recorded, with its 0-based index; a test can hold a prepare open. */
    var onPrepare: suspend (call: Int) -> Unit = {}

    /** The most [prepare] calls that were running at the same time. */
    var mostConcurrentPrepares = 0
        private set
    private var preparing = 0

    private val mutableState = MutableStateFlow<EngineState>(EngineState.Idle)
    override val state: StateFlow<EngineState> = mutableState.asStateFlow()

    private val mutableStalls = MutableSharedFlow<Unit>(extraBufferCapacity = BUFFER)
    override val stalls: SharedFlow<Unit> = mutableStalls.asSharedFlow()

    private val mutablePlayhead = MutableSharedFlow<Instant>(extraBufferCapacity = BUFFER)
    override val playhead: SharedFlow<Instant> = mutablePlayhead.asSharedFlow()

    override val stats = MutableStateFlow<PlaybackStats?>(null)

    /** Where this player ends up when asked for a target; by default exactly there. */
    var nearest: (target: Duration, segment: Duration) -> Duration = { target, _ -> target }

    override fun nearestToLive(
        target: Duration,
        segment: Duration,
    ): Duration = nearest(target, segment)

    private val mutableStopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = BUFFER)
    override val stopRequests: SharedFlow<Unit> = mutableStopRequests.asSharedFlow()

    fun emit(state: EngineState) {
        mutableState.value = state
    }

    fun stall() {
        check(mutableStalls.tryEmit(Unit))
    }

    fun showPlayhead(at: Instant) {
        check(mutablePlayhead.tryEmit(at))
    }

    fun requestStop() {
        check(mutableStopRequests.tryEmit(Unit))
    }

    override suspend fun prepare(
        stream: ResolvedStream,
        start: StartOptions,
    ) {
        prepared += Prepared(stream, start)
        tuning = start.tuning
        preparing++
        mostConcurrentPrepares = maxOf(mostConcurrentPrepares, preparing)
        try {
            onPrepare(prepared.size - 1)
        } finally {
            preparing--
        }
        mutableState.value = EngineState.Buffering
    }

    override fun play() {
        playCalls++
    }

    override fun pause() {
        pauseCalls++
    }

    override fun seekToLive() {
        seekToLiveCalls++
    }

    override fun setVariant(variant: Variant?) {
        variants += variant
    }

    override fun setSpeed(speed: Float) {
        speeds += speed
    }

    override fun setAudioOnly(on: Boolean) {
        audioOnly += on
    }

    override fun setLiveTuning(tuning: LiveTuning) {
        liveTunings += tuning
        this.tuning = tuning
    }

    override fun stop() {
        stopCalls++
        mutableState.value = EngineState.Idle
    }

    private companion object {
        const val BUFFER = 16
    }
}
