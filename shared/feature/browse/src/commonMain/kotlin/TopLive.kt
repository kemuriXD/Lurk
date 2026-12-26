package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.common.PlatformSlice

/**
 * What the Top Live list shows.
 *
 * [streams] hold the pages in the order they arrived, each page sorted by viewers. [slices] describe each shown
 * platform's first page; a failed later page leaves its slice loaded and appears in [loadMoreErrors]. A platform in
 * [retrying] is being asked again after a failure: its failure stays in [slices] or [loadMoreErrors] until the
 * answer lands. [page] says what the page as a whole shows. [canLoadMore] is true while some shown platform can
 * fetch its next page now: one whose next page failed waits for its Retry or has reached its end, and doesn't hold
 * the others back.
 *
 * The slices carry no value of their own. Their type is open because Swift export drops type arguments, and the code it
 * generates to build this state only compiles when any slice is accepted.
 */
data class TopLiveUiState(
    val filter: PlatformFilter,
    val streams: List<Stream>,
    val slices: Map<Platform, PlatformSlice<*>>,
    val canLoadMore: Boolean,
    val loadingMore: Boolean,
    val loadMoreErrors: Map<Platform, LurkError> = emptyMap(),
    val retrying: Set<Platform> = emptySet(),
    val refreshing: Boolean = false,
    val page: LivePage,
) {
    /**
     * The same as [slices], [loadMoreErrors] and [retrying], as one entry for each shown platform. Swift has to use
     * this: Swift export cannot hand over an enum inside a map or a set, and reading one that isn't empty ends the app.
     */
    val platforms: List<TopLivePlatform>
        get() =
            slices.map { (platform, slice) ->
                TopLivePlatform(platform, slice, loadMoreErrors[platform], platform in retrying)
            }
}

/** One shown platform in [TopLiveUiState]: its first page, why its next page failed, and whether it is asked again. */
data class TopLivePlatform(
    val platform: Platform,
    val slice: PlatformSlice<*>,
    val loadMoreError: LurkError?,
    val retrying: Boolean,
)

sealed interface TopLiveIntent {
    data class SelectFilter(
        val filter: PlatformFilter,
    ) : TopLiveIntent

    /** Fetches the next page of every shown platform that has one and no failed page waiting. Ignored while busy. */
    data object LoadMore : TopLiveIntent

    /** Reloads every platform's first page, keeping what is on screen until the answers land. */
    data object Refresh : TopLiveIntent

    /** Reloads a platform's failed first page, or its failed next page. */
    data class Retry(
        val platform: Platform,
    ) : TopLiveIntent
}
