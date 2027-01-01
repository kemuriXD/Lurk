package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.network.Backoff
import io.github.kemurixd.lurk.core.network.NetworkStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** Why a failed source is asked again. */
internal enum class Retry {
    /** The user or a change asked for it, or the network is back. */
    CALLED,

    /** Its time had come. */
    DUE,

    /** 7TV counts as down, and this request sees whether it is back. */
    PROBE,
}

/** Waits until a failed source should be asked again: five times soon, and then every 2 to 5 minutes. */
internal class RetryTimes(
    private val backoff: Backoff,
    private val network: NetworkStatus,
    private val health: SevenTvHealth,
) {
    /**
     * Returns when it is time for the next request. [asked] ends the wait early. [onWait] hears how long it will be,
     * which has no end while 7TV is down.
     */
    suspend fun await(
        source: EmoteSource,
        attempt: Int,
        error: LurkError,
        asked: Flow<Unit>,
        onWait: (Duration) -> Unit,
    ): Retry {
        val due =
            flow {
                if (!isDown(source)) {
                    val time = delayBefore(attempt, error)
                    onWait(time)
                    delay(time)
                }
                if (isDown(source)) onWait(Duration.INFINITE)
                val isProbe = source.provider == EmoteProvider.SEVENTV && health.awaitTurn()
                emit(if (isProbe) Retry.PROBE else Retry.DUE)
            }
        return merge(asked.map { Retry.CALLED }, networkIsBack(), due).first()
    }

    private fun isDown(source: EmoteSource) = source.provider == EmoteProvider.SEVENTV && health.isDown

    private fun networkIsBack(): Flow<Retry> =
        flow {
            network.isOnline.first { !it }
            network.isOnline.first { it }
            emit(Retry.CALLED)
        }

    /** A rate limit's `Retry-After` stretches the wait. */
    private fun delayBefore(
        attempt: Int,
        error: LurkError,
    ): Duration {
        val asked = (error as? LurkError.RateLimited)?.retryAfter
        if (attempt < QUICK_RETRIES) return backoff.delayFor(attempt, asked)
        return maxOf(SLOW_RETRY + SLOW_SPREAD * Random.nextDouble(), asked ?: Duration.ZERO)
    }

    private companion object {
        const val QUICK_RETRIES = 5
        val SLOW_RETRY = 2.minutes
        val SLOW_SPREAD = 3.minutes
    }
}
