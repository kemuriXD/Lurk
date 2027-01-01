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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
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
    private val progress = SourceStates(clock)
    private val store = SourceStore(api, cache, registry, config, clock, native)

    /** The channel's 7TV emote set id, once the channel's 7TV user has loaded (from cache or network). */
    val sevenTvSetId: StateFlow<String?> = store.sevenTvSetId

    /** Every source this channel has, and how it stands. Empty until [load]. */
    val states: StateFlow<Map<EmoteSource, EmoteState>> = progress.all

    /** How often each source was asked for anew. */
    private val requests = MutableStateFlow<Map<EmoteSource, Int>>(emptyMap())

    /**
     * Returns when every source has answered or failed once. Retries and refreshes go on in [retryScope], one job for
     * each source until that ends. Loading again after that shows nothing older than what is there.
     */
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

    /** Fetches every source again, however new it is. The old emotes stay until the new ones are there. */
    fun reload() = states.value.keys.forEach(::askFor)

    /** Fetches the channel's own 7TV set again, because changes to it may have been missed. */
    fun refreshSevenTv() = askFor(EmoteSource.SEVENTV_CHANNEL)

    private fun askFor(source: EmoteSource) = requests.update { it + (source to it.of(source) + 1) }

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
        val served = requests.value.of(source)
        var saved: SavedEmotes? = null
        // A cache that can't be read is like an empty one.
        guarded(source) {
            saved = store.showSaved(source, channel)
            0
        }
        saved?.let { progress.saved(source, it) }
        val outcome = saved?.takeIf { it.fresh }?.let { Outcome.Success(it.count) } ?: fetch(source, channel)
        retryScope.launch { keepUp(source, channel, outcome, served) }
        return outcome
    }

    private suspend fun fetch(
        source: EmoteSource,
        channel: EmoteChannel,
    ): Outcome<Int> {
        progress.loading(source)
        return guarded(source) { store.fetch(source, channel).also { progress.fetched(source, it) } }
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

    /**
     * Fetches [source] whenever it is asked for anew, and again after a failure until it works. [served] is how many
     * requests were made before the fetch that gave [first].
     */
    private suspend fun keepUp(
        source: EmoteSource,
        channel: EmoteChannel,
        first: Outcome<Int>,
        served: Int,
    ) {
        var outcome = first
        var done = served
        var attempt = 0
        while (true) {
            val failed = outcome as? Outcome.Failure
            val wait = failed?.let { delayBefore(attempt, it.error) } ?: Duration.INFINITE
            if (failed != null) progress.failed(source, failed.error, retryIn = wait)
            val called = isCalledWithin(wait, source, done, failed != null)
            attempt = if (called || failed == null) 0 else attempt + 1
            done = requests.value.of(source)
            outcome = fetch(source, channel)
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

    /** Waits for [time] at most. True when [source] was asked for anew, or the network is back after a failure. */
    private suspend fun isCalledWithin(
        time: Duration,
        source: EmoteSource,
        done: Int,
        failed: Boolean,
    ): Boolean {
        val asked = requests.filter { it.of(source) > done }.map { }
        val networkIsBack =
            flow {
                network.isOnline.first { !it }
                network.isOnline.first { it }
                emit(Unit)
            }
        val calls = if (failed) merge(asked, networkIsBack) else asked
        return withTimeoutOrNull(time) { calls.first() } != null
    }

    private companion object {
        const val QUICK_RETRIES = 5
        val SLOW_RETRY = 2.minutes
        val SLOW_SPREAD = 3.minutes
    }
}

private fun Map<EmoteSource, Int>.of(source: EmoteSource): Int = this[source] ?: 0
