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

    /** The page while its list is on the way. Nothing shows that it has the focus. */
    data object Loading : TvSpot

    /** The button of a message that stands instead of a list. */
    data object Answer : TvSpot

    /** "Browse live channels" on Following. */
    data object BrowseLive : TvSpot
}

/** The four ways the remote moves the focus. */
internal enum class TvMove { UP, DOWN, LEFT, RIGHT }
