package io.github.kemurixd.lurk.feature.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.storage.PlatformFilterSetting
import io.github.kemurixd.lurk.core.storage.SettingsStore
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.common.PlatformSlice
import io.github.kemurixd.lurk.feature.common.endingWith
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.common.sortedByViewers
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

/** What a refresh may move: the phone takes the new order, TV keeps every channel in its place. */
enum class RefreshStyle {
    NEW_ORDER,
    SAME_PLACES,
}

/**
 * The Top Live list: every platform's live streams, merged by viewers.
 *
 * The first page of each platform loads when [state] first has a collector, and they too appear in one step.
 * [TopLiveIntent.LoadMore] fetches the next
 * page of every shown platform that still has a cursor, sorts that batch and appends it below what is already there,
 * so nothing on screen moves. A platform that answers first waits a moment for the others, and a slow one lands below.
 * [TopLiveIntent.Refresh] starts over from the first pages. They wait for each other too, but a slow one keeps its
 * place among the others.
 * The platform filter only hides rows; it never reloads, and it is remembered. [state] follows what is loaded whether
 * or not anyone collects it, so a screen that comes back shows it at once. Collecting it ends when the view model is
 * cleared.
 *
 * While [state] is collected, every platform's first page is asked for again each minute, and as soon as a lost network
 * returns. [style] decides whether that may move channels. A page opened again, or a changed filter, always shows the
 * latest order.
 *
 * Call [onIntent] from the main thread.
 */
class TopLiveViewModel(
    platforms: List<StreamingPlatform>,
    dispatchers: DispatcherProvider,
    private val network: NetworkStatus,
    private val settings: SettingsStore,
    private val style: RefreshStyle,
    timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) : ViewModel() {
    private val feeds: Map<Platform, PagedFeed<Stream>> =
        platforms.associate { platform ->
            platform.id to
                PagedFeed(
                    platform,
                    viewModelScope,
                    dispatchers,
                    Stream::key,
                ) { source, cursor -> source.topLive(cursor) }
        }

    /** The next batch number. A new one puts its rows below all earlier batches. */
    private var nextBatch = FIRST_BATCH + 1

    private val held = HeldBatch(viewModelScope, newBatch = { nextBatch++ }, current = ::loaded)

    /** Null until the remembered filter has been read, so that no list is shown under the wrong one. */
    private val filter = MutableStateFlow<PlatformFilter?>(null)

    private val autoRefresh = AutoRefresh(network, timeSource)
    private var opened = false

    private val content: StateFlow<TopLiveUiState> =
        combine(
            filter.filterNotNull(),
            network.isOnline,
            combine(feeds.values.map { it.state }) {},
            held.shown,
        ) { selected, online, _, _ ->
            // Read here and not taken from the flows, which can be a step apart when a held page is let go.
            uiState(selected, online, held.shown.value ?: loaded())
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = uiState(PlatformFilter.ALL, network.isOnline.value, loaded()),
        )

    val state: StateFlow<TopLiveUiState> = autoRefresh.counting(content).endingWith(viewModelScope)

    init {
        viewModelScope.launch {
            val saved = settings.settings.first().browseFilter
            // A choice made while this was read wins.
            val taken = filter.compareAndSet(null, saved.toFilter())
            // The first pages may be waiting for a platform that turns out to be hidden.
            if (taken && filter.value != PlatformFilter.ALL) held.release()
        }
        viewModelScope.launch {
            autoRefresh.run(
                onOpen = ::open,
                onTimer = { revalidate(keepPlaces = style == RefreshStyle.SAME_PLACES) },
                onNetworkBack = { revalidate(keepPlaces = style == RefreshStyle.SAME_PLACES) },
            )
        }
    }

    /** Handles a user action. */
    fun onIntent(intent: TopLiveIntent) {
        when (intent) {
            is TopLiveIntent.SelectFilter -> {
                select(intent.filter)
            }

            TopLiveIntent.LoadMore -> {
                loadMore()
            }

            TopLiveIntent.Refresh -> {
                refresh()
            }

            is TopLiveIntent.Retry -> {
                feeds[intent.platform]?.retry { nextBatch++ }
            }
        }
    }

    /** Every platform starts over at the top of the list. The shown ones do so in one step. */
    private fun refresh() {
        autoRefresh.asked()
        val top = topBatch() ?: FIRST_BATCH
        val shown = shownFeeds()
        held.reload(shown, top)
        (feeds.values - shown).forEach { it.reload { top } }
    }

    private fun select(selected: PlatformFilter) {
        if (selected != filter.value) {
            held.release()
            retake()
        }
        filter.value = selected
        viewModelScope.launch { settings.update { it.copy(browseFilter = selected.toSetting()) } }
    }

    /**
     * The first opening loads the first pages, and the shown ones appear in one step. One that is late is mixed in,
     * unless that would move what is shown. A later opening takes the latest order, and asks again if that is due.
     */
    private fun open() {
        if (!opened) {
            opened = true
            autoRefresh.asked()
            val shown = shownFeeds()
            held.start(shown, FIRST_BATCH) {
                if (style == RefreshStyle.SAME_PLACES && topBatch() != null) nextBatch++ else FIRST_BATCH
            }
            (feeds.values - shown).forEach { it.start { FIRST_BATCH } }
            return
        }
        retake()
        if (autoRefresh.due) {
            autoRefresh.asked()
            revalidate(keepPlaces = false)
        }
    }

    /** The latest order, with every platform's first page at the top. */
    private fun retake() {
        val top = topBatch() ?: return
        feeds.values.forEach { it.retake(top) }
    }

    private fun revalidate(keepPlaces: Boolean) {
        // A platform with nothing loaded yet joins the top of the list, unless that would move what is shown.
        val top = topBatch()
        val batch = if (keepPlaces && top != null) ({ nextBatch++ }) else ({ topBatch() ?: FIRST_BATCH })
        feeds.values.forEach { it.revalidate(batch, keepPlaces) }
    }

    /** The batch at the top of the list, or null while nothing is loaded. */
    private fun topBatch(): Int? =
        feeds.values
            .mapNotNull {
                it.state.value.pages
                    .firstOrNull()
                    ?.id
            }.minOrNull()

    private fun shownFeeds(): List<PagedFeed<Stream>> =
        feeds.filterKeys((filter.value ?: PlatformFilter.ALL)::includes).values.toList()

    private fun loaded(): Map<Platform, PagedState<Stream>> = feeds.mapValues { it.value.state.value }

    /**
     * One load-more for all shown platforms together; while any of them is busy nothing starts. A platform whose next
     * page failed sits it out: a retryable failure waits for its Retry, and a dead end has no cursor left. The other
     * platforms keep paging.
     */
    private fun loadMore() {
        val shown = shownFeeds()
        if (held.shown.value == null && shown.none { it.busy }) {
            held.loadMore(shown.filter { it.state.value.canPageOn })
        }
    }

    private fun uiState(
        selected: PlatformFilter,
        online: Boolean,
        states: Map<Platform, PagedState<Stream>>,
    ): TopLiveUiState {
        val shown = states.filterKeys(selected::includes)
        val placedAs = shown.values.fold(emptyMap<String, Stream>()) { all, s -> all + s.placedAs }
        val streams =
            shown.values
                .flatMap { it.pages }
                .groupBy { it.id }
                .entries
                .sortedBy { it.key }
                .flatMap { (_, batch) -> batch.flatMap { it.items }.sortedKeepingPlaces(placedAs) }
        val moreErrors: Map<Platform, LurkError> =
            shown.mapNotNull { (platform, s) -> s.moreError?.let { platform to it } }.toMap()
        // Only a service with someone live may be offered in place of the chosen one.
        val withChannels =
            states
                .filterValues { s -> s.slice is PlatformSlice.Loaded && s.pages.any { it.items.isNotEmpty() } }
                .keys
        return TopLiveUiState(
            filter = selected,
            streams = streams,
            slices = shown.mapValues { it.value.slice },
            canLoadMore = shown.values.any { it.canPageOn },
            loadingMore = shown.values.any { it.loadingMore },
            loadMoreErrors = moreErrors,
            retrying = shown.filterValues { it.retrying }.keys,
            refreshing = shown.values.any { it.refreshing },
            page =
                livePage(
                    selected,
                    online,
                    shown.mapValues { it.value.slice },
                    streams.isNotEmpty(),
                    withChannels,
                ),
        )
    }

    private companion object {
        /** Where every platform's first page goes, so that they are sorted together. */
        const val FIRST_BATCH = 0

        /** By viewers, where a stream named in [placedAs] counts as it was there. */
        fun List<Stream>.sortedKeepingPlaces(placedAs: Map<String, Stream>): List<Stream> {
            val now = associateBy { it.key }
            return map { placedAs[it.key] ?: it }.sortedByViewers().map { now.getValue(it.key) }
        }

        fun PlatformFilterSetting.toFilter(): PlatformFilter =
            when (this) {
                PlatformFilterSetting.ALL -> PlatformFilter.ALL
                PlatformFilterSetting.TWITCH -> PlatformFilter.TWITCH
                PlatformFilterSetting.KICK -> PlatformFilter.KICK
            }

        fun PlatformFilter.toSetting(): PlatformFilterSetting =
            when (this) {
                PlatformFilter.ALL -> PlatformFilterSetting.ALL
                PlatformFilter.TWITCH -> PlatformFilterSetting.TWITCH
                PlatformFilter.KICK -> PlatformFilterSetting.KICK
            }
    }
}
