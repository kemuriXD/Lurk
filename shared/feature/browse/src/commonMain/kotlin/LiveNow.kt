package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.PlatformSlice
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.common.loadBoth
import io.github.kemurixd.lurk.feature.common.sortedByViewers
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.qualifier.named
import kotlin.time.Duration.Companion.seconds

/** Under this name [browseModule] binds [liveNow] as a `Flow<List<Stream>>`. */
val LIVE_NOW = named("liveNow")

/** How long the first list waits for a service that hasn't answered, so that it seldom comes in two halves. */
private val WAIT_FOR_ALL = 2.seconds

/**
 * The biggest live channels of all [platforms], most viewers first, for a place that only needs a few of them and must
 * not count as an opened Browse page. Every collector asks for itself: at once, and again each minute until it stops.
 *
 * A service that fails keeps its last answer. Nothing is sent before one has answered, and the flow never ends.
 */
fun liveNow(
    platforms: List<StreamingPlatform>,
    dispatchers: DispatcherProvider,
): Flow<List<Stream>> =
    channelFlow {
        val latest = MutableStateFlow<Map<Platform, List<Stream>>>(emptyMap())
        val asked =
            platforms.map { platform ->
                CompletableDeferred<Unit>().also { first ->
                    launch {
                        while (true) {
                            val answer = platform.biggest(dispatchers)
                            if (answer is PlatformSlice.Loaded) {
                                latest.update { it + (platform.id to answer.value.items) }
                            }
                            first.complete(Unit)
                            delay(REFRESH_EVERY)
                        }
                    }
                }
            }
        withTimeoutOrNull(WAIT_FOR_ALL) { asked.awaitAll() }
        latest.filter { it.isNotEmpty() }.collect { answers ->
            send(
                answers.values
                    .flatten()
                    .distinctBy { it.key }
                    .sortedByViewers(),
            )
        }
    }

private suspend fun StreamingPlatform.biggest(dispatchers: DispatcherProvider): PlatformSlice<Page<Stream>> =
    withContext(dispatchers.io) { loadBoth(listOf(this@biggest)) { it.topLive(cursor = null) } }.getValue(id)
