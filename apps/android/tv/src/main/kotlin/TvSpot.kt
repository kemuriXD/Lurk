package io.github.kemurixd.lurk.android.tv

import io.github.kemurixd.lurk.feature.common.PlatformFilter

/** Everything that can have the focus, outside of a stream. */
internal sealed interface TvSpot {
    data class Menu(
        val place: TvPlace,
    ) : TvSpot

    data object LiveChannels : TvSpot

    data class Filter(
        val filter: PlatformFilter,
    ) : TvSpot

    data class Card(
        val id: String,
    ) : TvSpot

    /** The button below Spotlight's big channel. */
    data object Watch : TvSpot

    /** A channel in a row of Spotlight. Without a [card] it is the row itself, while that is on its way. */
    data class InRow(
        val row: String,
        val card: String?,
    ) : TvSpot

    /** The page while its list is on the way. Nothing shows that it has the focus. */
    data object Loading : TvSpot

    /** The button of the small message about a service that doesn't respond. */
    data object TryAgain : TvSpot

    /** The button of a message that stands instead of a list. */
    data object Answer : TvSpot

    /** "Browse live channels" on Following. */
    data object BrowseLive : TvSpot
}

/** The four ways the remote moves the focus. */
internal enum class TvMove { UP, DOWN, LEFT, RIGHT }
