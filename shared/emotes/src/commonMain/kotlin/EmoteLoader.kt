package io.github.kemurixd.lurk.emotes

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.common.outcomeOf
import io.github.kemurixd.lurk.core.config.RemoteConfig
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.AlwaysOnline
import io.github.kemurixd.lurk.core.network.Backoff
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.storage.CacheStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** How one [source] went: the number of emotes it supplied, or why it failed. */
data class SourceResult(
    val source: EmoteSource,
    val outcome: Outcome<Int>,
)

/**
 * Loads a channel's emote sets into [registry]. Sources run in parallel and fail on their own. What was saved shows
 * first, however old it is; after 30 minutes it is also asked for again.
 *
 * A failed source is retried for as long as the channel is open: five times soon, then every 2 to 5 minutes, and at
 * once when the network is back.
 */
@Suppress("LongParameterList")
class EmoteLoader(
    api: EmoteApi,
    cache: CacheStore,
    registry: EmoteRegistry,
    config: StateFlow<RemoteConfig>,
    clock: Clock,
    private val native: NativeEmoteSource?,
    private val backoff: Backoff = Backoff(base = 2.seconds, max = 60.seconds),
    private val network: NetworkStatus = AlwaysOnline,
) {
    private val log = Logger.withTag("EmoteLoader")
    private val store = SourceStore(api, cache, registry, config, clock, native)

    /** The channel's 7TV emote set id, once the channel's 7TV user has loaded (from cache or network). */
    val sevenTvSetId: StateFlow<String?> = store.sevenTvSetId

    /** Returns when every source has answered or failed once. Retries go on in [retryScope]. */
    suspend fun load(
        channel: EmoteChannel,
        enabled: Set<EmoteProvider>,
        retryScope: CoroutineScope,
    ): List<SourceResult> {
        val sources = EmoteSource.entries.filter { applies(it, channel, enabled) }
        return coroutineScope {
            sources.map { source -> async { SourceResult(source, loadSource(source, channel, retryScope)) } }.awaitAll()
        }
    }

    private fun applies(
        source: EmoteSource,
        channel: EmoteChannel,
        enabled: Set<EmoteProvider>,
    ): Boolean =
        when {
            source == EmoteSource.NATIVE -> native != null
            source.twitchOnly && channel.platform != Platform.TWITCH -> false
            else -> source.provider in enabled
        }

    private suspend fun loadSource(
        source: EmoteSource,
        channel: EmoteChannel,
        retryScope: CoroutineScope,
    ): Outcome<Int> {
        var saved: SavedEmotes? = null
        // A cache that can't be read is like an empty one.
        guarded(source) {
            saved = store.showSaved(source, channel)
            0
        }
        val outcome =
            saved?.takeIf { it.fresh }?.let { Outcome.Success(it.count) }
                ?: guarded(source) { store.fetch(source, channel) }
        if (outcome is Outcome.Failure) retryScope.launch { retry(source, channel, outcome.error) }
        return outcome
    }

    /** Runs [block]; any failure, expected or not, is logged and returned. Cancellation propagates. */
    private suspend fun guarded(
        source: EmoteSource,
        block: suspend () -> Int,
    ): Outcome<Int> =
        try {
            outcomeOf(block).also {
                if (it is Outcome.Failure) log.w { "Emote source $source failed: ${it.error}" }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log.w(e) { "Emote source $source failed unexpectedly" }
            Outcome.Failure(LurkError.Unexpected)
        }

    /** Tries [source] until it works. A rate limit's `Retry-After` stretches the wait before the next attempt. */
    private suspend fun retry(
        source: EmoteSource,
        channel: EmoteChannel,
        firstError: LurkError,
    ) {
        var error: LurkError? = firstError
        var attempt = 0
        while (error != null) {
            val networkIsBack = networkReturnsWithin(delayBefore(attempt, error))
            attempt = if (networkIsBack) 0 else attempt + 1
            error = (guarded(source) { store.fetch(source, channel) } as? Outcome.Failure)?.error
        }
    }

    private fun delayBefore(
        attempt: Int,
        error: LurkError,
    ): Duration {
        val asked = (error as? LurkError.RateLimited)?.retryAfter
        if (attempt < QUICK_RETRIES) return backoff.delayFor(attempt, asked)
        return maxOf(SLOW_RETRY + SLOW_SPREAD * Random.nextDouble(), asked ?: Duration.ZERO)
    }

    /** Waits for [time] at most. True when the network was gone and is back. */
    private suspend fun networkReturnsWithin(time: Duration): Boolean =
        withTimeoutOrNull(time) {
            network.isOnline.first { !it }
            network.isOnline.first { it }
        } ?: false

    private companion object {
        const val QUICK_RETRIES = 5
        val SLOW_RETRY = 2.minutes
        val SLOW_SPREAD = 3.minutes
    }
}
