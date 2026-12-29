package io.github.kemurixd.lurk.android.phone

import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.testing.testStream

/** Made-up channels, for tests and for the committed pictures. */
private val Names =
    listOf(
        "Mossback" to "Rhythm Heroes",
        "PawnStorm" to "Chess",
        "quietfox" to "Just Chatting",
        "TideRunner" to "Harbor Tycoon",
        "nine_lanterns" to "Lantern Keep",
        "Orrery" to "Star Cartographer",
        "bramblecat" to "Garden Days",
        "VoltaicVee" to "Circuit Rally",
        "saltmarsh" to "Marsh Survival",
        "KiteHigh" to "Sky Courier",
    )

private val Titles =
    listOf(
        "Full run with no saves, then viewer picks",
        "Ranked climb continues | !commands",
        "Cozy morning stream, coffee first",
        "Building the biggest dock yet",
        "First look at the winter update",
    )

internal fun channel(index: Int): Stream {
    val (name, category) = Names[index % Names.size]
    val platform = if (index % 3 == 1) Platform.KICK else Platform.TWITCH
    val number = if (index < Names.size) "" else "${index / Names.size + 1}"
    return testStream(
        platform,
        login = name.lowercase() + number,
        displayName = name + number,
        viewers = 42_000L / (index + 1) + index,
        title = Titles[index % Titles.size],
        category = Category(platform, "$index", category, boxArtUrl = null),
    ).copy(thumbnailUrl = "https://pictures.invalid/$index.jpg")
}

internal fun live(
    count: Int = 20,
    filter: PlatformFilter = PlatformFilter.ALL,
    page: LivePage = LivePage.Channels(notResponding = null),
    canLoadMore: Boolean = true,
    refreshing: Boolean = false,
): TopLiveUiState =
    TopLiveUiState(
        filter = filter,
        streams = List(count, ::channel),
        slices = emptyMap(),
        canLoadMore = canLoadMore,
        loadingMore = false,
        loadMoreErrors = emptyMap(),
        retrying = emptySet(),
        refreshing = refreshing,
        page = page,
    )
