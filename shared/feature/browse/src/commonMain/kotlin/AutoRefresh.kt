package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.network.NetworkStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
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

/** A page counts as left once it has had no collector for this long, which a turned phone never does. */
private const val LEFT_AFTER_MILLIS = 5_000L

/**
 * Says when a page of live channels is opened and when it is due again: every [REFRESH_EVERY] while its state has a
 * collector and there is a network, and as soon as a lost network returns. Call from the main thread.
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

    /** Notes that the page was asked for just now. Without a network that got no answer, so its return still counts. */
    fun asked() {
        askedAt = timeSource.markNow()
        lostNetwork = !network.isOnline.value
    }

    /** [state], with its collectors counted. */
    fun <T> counting(state: StateFlow<T>): StateFlow<T> = CountedStateFlow(state, watchers)

    /**
     * Calls [onOpen] when the page is opened, first or again after it was left, and then [onTimer] and
     * [onNetworkBack] when they are due. Never returns.
     */
    suspend fun run(
        onOpen: () -> Unit,
        onTimer: () -> Unit,
        onNetworkBack: () -> Unit,
    ) {
        SharingStarted
            .WhileSubscribed(LEFT_AFTER_MILLIS)
            .command(watchers)
            .collectLatest { command ->
                if (command != SharingCommand.START) return@collectLatest
                onOpen()
                refresh(onTimer, onNetworkBack)
            }
    }

    /** Nothing is asked for while nobody looks, though the page does not count as left yet. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun refresh(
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
