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

    /** Nothing is live. [on] is the one service shown, or null for all, and [instead] another with someone live. */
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
 * The page for a list filtered by [filter]. [slices] are the shown platforms' halves of it, [hasRows] whether any
 * channel is there to draw, and [withChannels] the platforms, shown or not, that are loaded and have someone live.
 * Channels already there are never taken away.
 */
internal fun livePage(
    filter: PlatformFilter,
    online: Boolean,
    slices: Map<Platform, PlatformSlice<*>>,
    hasRows: Boolean,
    withChannels: Set<Platform> = emptySet(),
): LivePage {
    val failed = slices.filterValues { it is PlatformSlice.Failed }.keys
    return when {
        // Without a network no service is to blame.
        hasRows -> LivePage.Channels(failed.firstOrNull().takeIf { online })

        !online -> LivePage.Offline

        slices.values.any { it == PlatformSlice.Loading } -> LivePage.Loading

        failed.isNotEmpty() -> LivePage.NotResponding(failed.singleOrNull())

        else -> quiet(filter, withChannels)
    }
}

private fun quiet(
    filter: PlatformFilter,
    withChannels: Set<Platform>,
): LivePage {
    val on =
        when (filter) {
            PlatformFilter.ALL -> null
            PlatformFilter.TWITCH -> Platform.TWITCH
            PlatformFilter.KICK -> Platform.KICK
        }
    return LivePage.Quiet(on, on?.let { shown -> withChannels.firstOrNull { it != shown } })
}
