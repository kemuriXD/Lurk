package io.github.kemurixd.lurk.feature.player

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration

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
        // Kick's segment length is only known to the engine: the session never reads its playlists.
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
        engine.seekToLive()
    }

    fun isBehind(playback: Playback): Boolean =
        playback.isBehindLive(engine.stats.value?.latency, engine::nearestToLive)

    /** Nothing plays any more. */
    fun reset() {
        mutableBehind.value = false
    }

    private fun update(playback: Playback) {
        mutableBehind.value = playback.hasPlayed && isBehind(playback)
    }
}
