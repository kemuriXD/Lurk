package io.github.kemurixd.lurk.feature.browse

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** How long the answers of several platforms wait for each other, counted from the first one. */
private val HOLD_FOR = 1.seconds

/**
 * Asks several platforms for a page at once and shows their answers in one step. From the first page that lands,
 * [shown] stays what it was right before, until every platform has answered or failed, or until [HOLD_FOR] is over.
 * [current] gives what is loaded.
 *
 * Call from the main thread.
 */
internal class HeldBatch<S : Any>(
    private val scope: CoroutineScope,
    private val newBatch: () -> Int,
    private val current: () -> S,
) {
    private val held = MutableStateFlow<S?>(null)

    /** What stays on screen in place of what is loaded. Null while nothing is held back. */
    val shown: StateFlow<S?> = held.asStateFlow()

    private var round: Job? = null

    /**
     * Loads the next page of each of [feeds] as one batch, so that they can be sorted together. A page that is later
     * than [HOLD_FOR] gets a batch of its own, which puts it below everything shown by then.
     */
    fun loadMore(feeds: List<PagedFeed<*>>) {
        var shared: Int? = null
        together(feeds) { feed, hold ->
            feed.loadMore { if (hold()) shared ?: newBatch().also { shared = it } else newBatch() }
        }
    }

    /** Loads the first page of each of [feeds] into [batch]. One that is later than [HOLD_FOR] goes to [lateBatch]. */
    fun start(
        feeds: List<PagedFeed<*>>,
        batch: Int,
        lateBatch: () -> Int,
    ) {
        together(feeds) { feed, hold -> feed.start { if (hold()) batch else lateBatch() } }
    }

    /** Reloads each of [feeds] into [batch]. A late one still lands there, among the others. */
    fun reload(
        feeds: List<PagedFeed<*>>,
        batch: Int,
    ) {
        together(feeds) { feed, hold ->
            feed.reload {
                hold()
                batch
            }
        }
    }

    /** Shows what is held back, and lets pages still on their way show as they land. */
    fun release() {
        round?.cancel()
        round = null
        held.value = null
    }

    /** Runs [load] for each of [feeds]; it calls `hold` when a page has landed. One on its own waits for nobody. */
    private fun together(
        feeds: List<PagedFeed<*>>,
        load: (feed: PagedFeed<*>, hold: () -> Boolean) -> Job?,
    ) {
        release()
        if (feeds.size < 2) {
            feeds.forEach { load(it) { false } }
            return
        }
        val loads = mutableListOf<Job>()
        // Lazy, so the loads can recognise their round before it runs.
        val asked =
            scope.launch(start = CoroutineStart.LAZY) {
                select { loads.forEach { load -> load.onJoin {} } }
                withTimeoutOrNull(HOLD_FOR) { loads.joinAll() }
                release()
            }
        round = asked
        feeds.mapNotNullTo(loads) { feed -> load(feed) { holdFor(asked) } }
        asked.start()
    }

    /** Keeps the screen as it is, if [asked] is still the round being waited for. */
    private fun holdFor(asked: Job): Boolean {
        if (round !== asked) return false
        if (held.value == null) held.value = current()
        return true
    }
}
