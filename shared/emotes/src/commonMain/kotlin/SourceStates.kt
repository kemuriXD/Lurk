package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.LurkError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** Keeps the [EmoteState] of every source of one channel. */
internal class SourceStates(
    private val clock: Clock,
) {
    private val states = MutableStateFlow<Map<EmoteSource, EmoteState>>(emptyMap())
    val all: StateFlow<Map<EmoteSource, EmoteState>> = states.asStateFlow()

    fun loading(source: EmoteSource) = set(source) { EmoteState.Loading(it) }

    fun saved(
        source: EmoteSource,
        saved: SavedEmotes,
    ) = set(source) { loaded(saved.count, fromCache = true, saved.fetchedAt) }

    fun fetched(
        source: EmoteSource,
        count: Int,
    ) = set(source) { loaded(count, fromCache = false, clock.now()) }

    /** The next try is in [retryIn], or at a time nobody knows yet when that has no end. */
    fun failed(
        source: EmoteSource,
        error: LurkError,
        retryIn: Duration,
    ) = set(source) { shown ->
        EmoteState.Failed(error, shown, retryIn.takeIf { it.isFinite() }?.let { clock.now() + it })
    }

    private fun loaded(
        count: Int,
        fromCache: Boolean,
        at: Instant,
    ): EmoteState = if (count == 0) EmoteState.None else EmoteState.Loaded(count, fromCache, at)

    private fun set(
        source: EmoteSource,
        state: (shown: Int) -> EmoteState,
    ) = states.update { it + (source to state(it[source]?.shown ?: 0)) }
}
