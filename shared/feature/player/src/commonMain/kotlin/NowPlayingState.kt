package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.playback.AdState
import io.github.kemurixd.lurk.playback.ProxyStatus
import io.github.kemurixd.lurk.playback.Variant
import kotlin.time.Instant

/**
 * What the player shows. It carries no master URL, header or proxy credential, and [Variant.toString] shows only its
 * playlist's host, so this state's `toString()` holds no playlist path or token.
 */
data class NowPlayingState(
    val stream: Stream? = null,
    val phase: Phase = Phase.Idle,
    val adState: AdState = AdState.None,
    val proxyStatus: ProxyStatus = ProxyStatus.NotUsed,
    val variants: List<Variant> = emptyList(),
    /** Null is Auto. */
    val variant: Variant? = null,
    val audioOnly: Boolean = false,
    val speed: Float = 1f,
    val lowLatency: Boolean = true,
    val sleepAt: Instant? = null,
    val host: PlayerHostState = PlayerHostState.Hidden,
)

sealed interface Phase {
    data object Idle : Phase

    data object Resolving : Phase

    data object Buffering : Phase

    /**
     * The stream was interrupted and is coming back: a rebuffer that has lasted a few seconds or happens offline, or a
     * reconnect after a network failure. A short rebuffer shows [Buffering].
     */
    data object Reconnecting : Phase

    data object Playing : Phase

    data object Paused : Phase

    data object Ended : Phase

    /**
     * The channel was not live when the stream was resolved (a card from a list loaded a while ago): the platform has
     * no playlist for it. Nothing to retry; the player offers the channel page instead.
     */
    data object Offline : Phase

    /**
     * Playback stopped on [error]. [decoder] marks a decoder failure on the last codec (H.264): nothing is left to
     * fall back to, but such a failure can be transient, so the player says so and offers Retry.
     */
    data class Failed(
        val error: LurkError,
        val decoder: Boolean = false,
    ) : Phase
}
