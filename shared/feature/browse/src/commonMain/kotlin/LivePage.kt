package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.common.PlatformSlice

/** What a whole page of live channels shows. */
sealed class LivePage {
    data object Loading : LivePage()

    /** No network and nothing to show. */
    data object Offline : LivePage()

    /** There are channels. [notResponding] is a service whose half of the list failed. */
    data class Channels(
        val notResponding: Platform?,
    ) : LivePage()

    /** Nothing is live. [on] is the one service shown, or null for all, and [instead] the one to offer in its place. */
    data class Quiet(
        val on: Platform?,
        val instead: Platform?,
    ) : LivePage()

    /** Nothing to show because a service failed. A null [platform] means every service shown did. */
    data class NotResponding(
        val platform: Platform?,
    ) : LivePage()
}

/**
 * The page for a list filtered by [filter]. [slices] are the shown platforms' halves of it, [available] every platform
 * the app has, and [hasRows] whether any channel is there to draw. Channels already there are never taken away.
 */
internal fun livePage(
    filter: PlatformFilter,
    online: Boolean,
    available: Set<Platform>,
    slices: Map<Platform, PlatformSlice<*>>,
    hasRows: Boolean,
): LivePage {
    val failed = slices.filterValues { it is PlatformSlice.Failed }.keys
    return when {
        // Without a network no service is to blame.
        hasRows -> LivePage.Channels(failed.firstOrNull().takeIf { online })

        !online -> LivePage.Offline

        slices.values.any { it == PlatformSlice.Loading } -> LivePage.Loading

        failed.isNotEmpty() -> LivePage.NotResponding(failed.singleOrNull())

        else -> quiet(filter, available)
    }
}

private fun quiet(
    filter: PlatformFilter,
    available: Set<Platform>,
): LivePage {
    val on =
        when (filter) {
            PlatformFilter.ALL -> null
            PlatformFilter.TWITCH -> Platform.TWITCH
            PlatformFilter.KICK -> Platform.KICK
        }
    return LivePage.Quiet(on, on?.let { shown -> available.firstOrNull { it != shown } })
}
