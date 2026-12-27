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

/** How long the pages of one load-more wait for each other, counted from the first answer. */
private val HOLD_FOR = 1.seconds

/**
 * Loads the next page of several platforms as one batch, so that they can be sorted together. The pages that are in
 * first are held back until every platform has answered or failed, or until [HOLD_FOR] is over. A page that is later
 * than that gets a batch of its own from [newBatch], which puts it below everything shown by then.
 *
 * Call from the main thread.
 */
internal class HeldBatch(
    private val scope: CoroutineScope,
    private val newBatch: () -> Int,
) {
    private val held = MutableStateFlow<Int?>(null)

    /** The batch that is loaded and must not be shown yet. */
    val id: StateFlow<Int?> = held.asStateFlow()

    private var round: Job? = null

    /** Loads the next page of each of [feeds]. One platform on its own has nobody to wait for. */
    fun loadMore(feeds: List<PagedFeed<*>>) {
        release()
        if (feeds.size < 2) {
            feeds.forEach { it.loadMore(newBatch) }
            return
        }
        val loads = mutableListOf<Job>()
        // Lazy, so the loads can recognise their round before it runs.
        val current =
            scope.launch(start = CoroutineStart.LAZY) {
                select { loads.forEach { load -> load.onJoin {} } }
                withTimeoutOrNull(HOLD_FOR) { loads.joinAll() }
                release()
            }
        round = current
        feeds.mapNotNullTo(loads) { feed -> feed.loadMore { batchIn(current) } }
        current.start()
    }

    /** Shows what is held back. Pages still on their way land below it. */
    fun release() {
        round?.cancel()
        round = null
        held.value = null
    }

    private fun batchIn(asked: Job): Int =
        if (round === asked) held.value ?: newBatch().also { held.value = it } else newBatch()
}
