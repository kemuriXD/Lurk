package io.github.kemurixd.lurk.feature.player

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Keeps the [engine]'s live target right for the playback [NowPlaying] hands it, and tells how far that is from it.
 * [lowLatency] is the viewer's choice for the current stream. Used on the main dispatcher only.
 */
internal class LiveDistance(
    private val engine: PlayerEngine,
    private val lowLatency: () -> Boolean,
) {
    private val mutableBehind = MutableStateFlow(false)
    val behind: StateFlow<Boolean> = mutableBehind.asStateFlow()

    /** Runs from a pause or a jump to live until the picture is there; see [awaitLive]. */
    private var onItsWay: Job? = null

    fun onStall(playback: Playback) {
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

    /** The session's answer for Twitch; null until it has read a media playlist. */
    fun onSessionSegment(
        playback: Playback,
        segment: Duration?,
    ) {
        playback.segment = segment
        applyTuning(playback)
    }

    /** The engine has the stream, but its stats may still be the previous one's. */
    fun onPrepared(playback: Playback) {
        playback.oldStats = engine.stats.value
    }

    /**
     * New stats, or a first picture. The first target is best taken before that picture: a jump after it throws away
     * what has been loaded. The stats from before the stream was prepared are not taken until it has played.
     */
    fun onStats(playback: Playback) {
        val stats = engine.stats.value
        if (!playback.hasPlayed && stats != null && stats == playback.oldStats) return
        playback.oldStats = null
        // Kick's segment length is only known to the engine: the session doesn't tell it.
        val segment = stats?.segment
        if (playback.segment == null && segment != null) {
            playback.segment = segment
            applyTuning(playback)
        }
        update(playback)
    }

    fun applyTuning(playback: Playback) {
        val resolved = playback.resolved ?: return
        val tuning = playback.tuningFor(resolved, lowLatency())
        if (tuning == playback.applied) return
        val hadTarget = playback.applied?.targetOffset != null
        playback.applied = tuning
        engine.setLiveTuning(tuning)
        update(playback)
        // The first target arrives after the stream was started at the playlist's own offset, which can be far
        // further back than catch-up at a few percent closes in minutes: jump there once instead.
        if (!hadTarget && tuning.targetOffset != null && isBehind(playback)) jumpToLive(playback)
    }

    fun jumpToLive(playback: Playback) {
        playback.moving = true
        awaitLive(playback)
        engine.seekToLive()
    }

    fun isBehind(playback: Playback): Boolean {
        val latency = engine.stats.value?.latency
        return playback.resolved != null && latency != null &&
            engine.isBehindLive(latency, playback.applied?.targetOffset, playback.segment)
    }

    /**
     * After a pause every engine plays from live, or from close to it, so until then nothing is behind. Meanwhile the
     * numbers may still be those of the place it leaves. They count again once it is near live, or has played for
     * [TO_LIVE] without getting there.
     */
    fun awaitLive(playback: Playback) {
        onItsWay?.cancel()
        onItsWay =
            playback.scope.launch {
                do {
                    engine.state.first { it == EngineState.Playing }
                    val stopped = withTimeoutOrNull(TO_LIVE) { engine.state.first { it != EngineState.Playing } }
                } while (stopped != null)
                onItsWay = null
                update(playback)
            }
        update(playback)
    }

    /** Nothing plays any more. */
    fun reset() {
        onItsWay?.cancel()
        mutableBehind.value = false
    }

    private fun update(playback: Playback) {
        val isBehind = playback.hasPlayed && isBehind(playback)
        val plays = playback.play && engine.state.value == EngineState.Playing
        if (plays && !isBehind && engine.stats.value?.latency != null) onItsWay?.cancel()
        mutableBehind.value = isBehind && onItsWay?.isActive != true
    }

    internal companion object {
        /** How long a picture may take to get to live after a play or a jump, before it counts as behind. */
        val TO_LIVE = 5.seconds
    }
}
