package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.feature.common.PlatformSlice
import io.github.kemurixd.lurk.feature.common.loadBoth
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One platform's paged list. It loads the first page, then the page after [PagedState.cursor] on request, each in its
 * own job. A result is shown only if its job is still the registered one, so a refresh drops loads it replaced.
 * Pages repeating an item (by [keyOf]) are shown once. Call from the main thread.
 *
 * Every load asks for its batch when its answer lands, so a slow next page or retry can go below whatever overtook it.
 *
 * [revalidate] asks for the first page again without showing that it does. Its job is apart from the loads a viewer
 * asks for, so it never gets in the way of [loadMore].
 */
internal class PagedFeed<T>(
    private val platform: StreamingPlatform,
    private val scope: CoroutineScope,
    private val dispatchers: DispatcherProvider,
    private val keyOf: (T) -> String,
    private val fetch: suspend (StreamingPlatform, String?) -> Outcome<Page<T>>,
) {
    private val mutableState = MutableStateFlow(PagedState<T>())
    val state: StateFlow<PagedState<T>> = mutableState.asStateFlow()

    private var running: Job? = null
    private var revalidating: Job? = null

    /** True while a load the viewer can see is running. */
    val busy: Boolean get() = running?.isActive == true

    /** Loads the first page, and returns null if it already has been or is on its way. */
    fun start(batch: () -> Int = { 0 }): Job? =
        if (running == null && mutableState.value.slice == PlatformSlice.Loading) {
            launch(cursor = null, first = true, batch = batch)
        } else {
            null
        }

    /**
     * Fetches the page after the cursor. Does nothing, and returns null, while a load runs or when there is no next
     * page. [batch] is called when a page has landed, right before it is added.
     */
    fun loadMore(batch: () -> Int = { 0 }): Job? {
        val current = mutableState.value
        return if (running == null && current.canLoadMore) {
            launch(current.cursor, first = false, batch = batch)
        } else {
            null
        }
    }

    /** Reloads a failed first page, or tries a failed load-more again, keeping the failure on screen meanwhile. */
    fun retry(batch: () -> Int = { 0 }) {
        if (running != null) return
        val current = mutableState.value
        when {
            current.slice is PlatformSlice.Failed -> {
                launch(cursor = null, first = true, batch = batch, retry = true)
            }

            current.moreError != null && current.canLoadMore -> {
                launch(current.cursor, first = false, batch = batch, retry = true)
            }
        }
    }

    /**
     * Asks for the first page again while keeping everything on screen: no skeleton, and a failure stays put, unmarked,
     * until the answer lands. The new first page then replaces all pages. If it fails, the pages stay and the failure
     * shows as the first page's. Before anything has loaded this is [start]. Returns the load to wait for.
     */
    fun reload(batch: () -> Int = { 0 }): Job? {
        if (mutableState.value.slice == PlatformSlice.Loading) {
            start(batch)
            return running
        }
        running?.cancel()
        running = null
        return launch(cursor = null, first = true, batch = batch, quiet = true)
    }

    /**
     * Asks for the first page again, replacing an earlier such request. The answer takes the first page's place and
     * the later pages stay below it. With [keepPlaces] it only brings the items on screen up to date, and the new
     * order waits for [retake]. A failure keeps the pages and shows as the first page's, and a failed list recovers
     * this way without a Retry. [batch] is where the first page goes, unless it keeps its place.
     */
    fun revalidate(
        batch: () -> Int,
        keepPlaces: Boolean,
    ) {
        val current = mutableState.value
        if (current.slice == PlatformSlice.Loading) {
            start(batch)
            return
        }
        // What the viewer asked for is on its way and will answer the same question.
        if (current.retrying || current.refreshing) return
        revalidating?.cancel()
        revalidating =
            scope.launch {
                val result = fetchPage(cursor = null)
                val landed = batch()
                mutableState.update { it.revalidated(result, landed, keepPlaces, keyOf) }
            }
    }

    /** Puts the first page in its own order, a held back one too, and into [batch], the top one of the list. */
    fun retake(batch: Int) {
        mutableState.update { it.retaken(batch, keyOf) }
    }

    /** Drops whatever is loaded or loading and starts again from the first page, with the skeleton. */
    fun refresh(batch: Int = 0) {
        revalidating?.cancel()
        running?.cancel()
        running = null
        mutableState.value = PagedState()
        launch(cursor = null, first = true, batch = { batch })
    }

    private fun launch(
        cursor: String?,
        first: Boolean,
        batch: () -> Int,
        retry: Boolean = false,
        quiet: Boolean = false,
    ): Job {
        // A first page the viewer asked for replaces whatever a quiet one would bring.
        if (first) revalidating?.cancel()
        mutableState.update {
            when {
                quiet -> it.copy(refreshing = true, loadingMore = false, retrying = false)
                retry -> it.copy(retrying = true)
                first -> PagedState(slice = PlatformSlice.Loading)
                else -> it.copy(loadingMore = true, moreError = null)
            }
        }
        // Lazy, so the job is registered before it runs and can recognise itself in [running].
        val job = scope.launch(start = CoroutineStart.LAZY) { load(cursor, first, batch) }
        running = job
        job.start()
        return job
    }

    private suspend fun load(
        cursor: String?,
        first: Boolean,
        batch: () -> Int,
    ) {
        val job = currentCoroutineContext().job
        try {
            val result = fetchPage(cursor)
            if (running === job) {
                // A failure adds no page, so it takes no batch.
                val landed = if (result is PlatformSlice.Loaded) batch() else 0
                mutableState.update { it.settled(result, first, landed, keyOf) }
            }
        } finally {
            if (running === job) {
                running = null
                mutableState.update { it.copy(loadingMore = false, retrying = false, refreshing = false) }
            }
        }
    }

    private suspend fun fetchPage(cursor: String?): PlatformSlice<Page<T>> =
        withContext(dispatchers.io) { loadBoth(listOf(platform)) { fetch(it, cursor) } }.getValue(platform.id)
}
