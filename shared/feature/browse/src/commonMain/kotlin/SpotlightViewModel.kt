package io.github.kemurixd.lurk.feature.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.CategorySort
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.feature.common.PlatformSlice
import io.github.kemurixd.lurk.feature.common.endingWith
import io.github.kemurixd.lurk.feature.common.loadBoth
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

/**
 * Spotlight: the biggest live channels, then the biggest categories of all services, under one picked channel. It
 * opens on the biggest channel. The pick follows focus once that has rested for a moment.
 *
 * A row is requested when it is the next one below focus. While [state] is collected, the requested rows are asked for
 * again each minute, and as soon as a lost network returns. Such a refresh only changes numbers in place: channels and
 * rows move, appear or leave when the page is opened again. Collecting [state] ends when the view model is cleared.
 *
 * Call [onIntent] from the main thread.
 */
class SpotlightViewModel(
    private val platforms: List<StreamingPlatform>,
    private val dispatchers: DispatcherProvider,
    private val network: NetworkStatus,
    timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) : ViewModel() {
    private val board = MutableStateFlow(SpotlightBoard())
    private val ids: Set<Platform> = platforms.map { it.id }.toSet()

    private val autoRefresh = AutoRefresh(network, timeSource)
    private var opened = false

    /** The request in flight for each row, and for the category lists, by ID. */
    private val requests = mutableMapOf<String, Job>()
    private var picking: Job? = null

    /** Emits nothing: it loads and refreshes for as long as the state is shared. */
    private val loading: Flow<Nothing> =
        flow {
            open()
            autoRefresh.run(
                onTimer = { refresh(newOrder = false, replace = false) },
                onNetworkBack = { refresh(newOrder = false, replace = true) },
            )
        }

    val state: StateFlow<SpotlightUiState> =
        autoRefresh
            .counting(
                merge(combine(board, network.isOnline) { held, online -> held.uiState(ids, online) }, loading).stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS, replayExpirationMillis = 0),
                    initialValue = board.value.uiState(ids, network.isOnline.value),
                ),
            ).endingWith(viewModelScope)

    /** Handles a user action. */
    fun onIntent(intent: SpotlightIntent) {
        when (intent) {
            is SpotlightIntent.Focus -> {
                focus(intent.row, intent.stream)
            }

            SpotlightIntent.Refresh -> {
                autoRefresh.asked()
                refresh(newOrder = true, replace = true)
            }
        }
    }

    private fun focus(
        row: String,
        stream: String?,
    ) {
        board.update { it.copy(focused = row) }
        loadAhead()
        picking?.cancel()
        if (stream == null) return
        picking =
            viewModelScope.launch {
                delay(PICK_AFTER)
                board.update { it.copy(picked = stream) }
            }
    }

    /** The first opening loads the top of the page. A later one takes the latest order, and asks again if due. */
    private fun open() {
        if (!opened) {
            opened = true
            autoRefresh.asked()
            loadAhead()
            loadCategories(platforms, newOrder = true, replace = false)
            return
        }
        board.update { it.reordered() }
        loadAhead()
        if (autoRefresh.due) {
            autoRefresh.asked()
            refresh(newOrder = true, replace = true)
        }
    }

    /**
     * Asks again for the requested rows. The category lists are only asked for again with [newOrder]; otherwise just
     * the ones that are still missing. With [replace] a request still in flight is dropped for a new one.
     */
    private fun refresh(
        newOrder: Boolean,
        replace: Boolean,
    ) {
        val rows = board.value.rows.keys
        rows.forEach { load(it, newOrder, replace) }
        val lists = if (newOrder) platforms else platforms.filter { it.id !in board.value.categories }
        loadCategories(lists, newOrder, replace)
    }

    private fun loadAhead() {
        board.value.wanted.forEach { id ->
            board.update { it.copy(rows = it.rows + (id to RowData())) }
            load(id, newOrder = true, replace = false)
        }
    }

    private fun load(
        id: String,
        newOrder: Boolean,
        replace: Boolean,
    ) {
        request(id, replace) {
            if (id == LIVE_ROW) {
                val answers = askEach(platforms) { it.topLive(cursor = null) }
                board.update { it.liveAnswered(answers, newOrder) }
            } else {
                val category = board.value.categoryRows.firstOrNull { it.id == id } ?: return@request
                val listing = platforms.filter { it.id in category.ids }
                val answers =
                    askEach(listing) {
                        it.liveInCategory(category.ids.getValue(it.id), cursor = null, CategorySort.VIEWERS_HIGH)
                    }
                // The row may have dropped out of the top categories meanwhile.
                board.update { held ->
                    val row = held.rows[id] ?: return@update held
                    held.copy(rows = held.rows + (id to row.answered(answers, newOrder)))
                }
            }
            loadAhead()
        }
    }

    private fun loadCategories(
        from: List<StreamingPlatform>,
        newOrder: Boolean,
        replace: Boolean,
    ) {
        if (from.isEmpty()) return
        request(CATEGORY_LISTS, replace) {
            val answers = askEach(from) { it.categories(cursor = null) }
            val before = board.value.categoryRows.associate { it.id to it.ids }
            board.update { it.categoriesAnswered(answers, newOrder) }
            // A row that learnt of another service's ID is asked again, now with both.
            board.value.categoryRows
                .filter { row -> row.id in board.value.rows && before[row.id].let { it != null && it != row.ids } }
                .forEach { load(it.id, newOrder, replace = true) }
            loadAhead()
        }
    }

    private fun request(
        id: String,
        replace: Boolean,
        block: suspend () -> Unit,
    ) {
        val running = requests[id]
        if (running?.isActive == true) {
            if (!replace) return
            running.cancel()
        }
        requests[id] = viewModelScope.launch { block() }
    }

    private suspend fun <T> askEach(
        from: List<StreamingPlatform>,
        call: suspend (StreamingPlatform) -> Outcome<T>,
    ): Map<Platform, PlatformSlice<T>> = withContext(dispatchers.io) { loadBoth(from, call) }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val CATEGORY_LISTS = "categories"
    }
}
