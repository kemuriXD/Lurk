package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.network.NetworkStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** How often a page of live channels is asked for again while someone looks at it. */
internal val REFRESH_EVERY = 60.seconds

/**
 * Says when a page of live channels is due again: every [REFRESH_EVERY] while its state has a collector and there is a
 * network, and as soon as a lost network returns. Call from the main thread.
 */
internal class AutoRefresh(
    private val network: NetworkStatus,
    private val timeSource: TimeSource.WithComparableMarks,
) {
    private val watchers = MutableStateFlow(0)
    private var askedAt = timeSource.markNow()
    private var lostNetwork = false

    /** Whether a page that is opened again should ask at once. */
    val due: Boolean
        get() = network.isOnline.value && (lostNetwork || askedAt.elapsedNow() >= REFRESH_EVERY)

    /** Notes that the page was asked for just now. */
    fun asked() {
        askedAt = timeSource.markNow()
        lostNetwork = false
    }

    /**
     * [state], with its collectors counted. A shared state outlives its last collector for a while, and nothing may be
     * asked for during that time.
     */
    fun <T> counting(state: StateFlow<T>): StateFlow<T> = CountedStateFlow(state, watchers)

    /** Calls [onTimer] and [onNetworkBack] when they are due. Never returns. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun run(
        onTimer: () -> Unit,
        onNetworkBack: () -> Unit,
    ) {
        val watched = watchers.map { it > 0 }.distinctUntilChanged()
        combine(watched, network.isOnline) { looking, online -> looking to online }
            .collectLatest { (looking, online) ->
                if (!online) lostNetwork = true
                if (!looking || !online) return@collectLatest
                if (lostNetwork) {
                    asked()
                    onNetworkBack()
                }
                while (true) {
                    delay(REFRESH_EVERY - askedAt.elapsedNow())
                    asked()
                    onTimer()
                }
            }
    }
}

@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class CountedStateFlow<T>(
    private val source: StateFlow<T>,
    private val collectors: MutableStateFlow<Int>,
) : StateFlow<T> by source {
    override suspend fun collect(collector: FlowCollector<T>): Nothing {
        collectors.update { it + 1 }
        try {
            source.collect(collector)
        } finally {
            collectors.update { it - 1 }
        }
    }
}
