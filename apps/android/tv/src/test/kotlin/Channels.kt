package io.github.kemurixd.lurk.android.tv

import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.testing.testStream
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Every TV is this big to the app: 960 by 540, whatever its picture has. */
internal const val TV = "w960dp-h540dp-land-television-xhdpi"

/** What the clock says in every test and picture. */
internal val NOW = Instant.parse("2026-11-20T20:00:00Z")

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

internal fun channel(index: Int): Stream {
    val (name, category) = Names[index % Names.size]
    val platform = if (index % 3 == 1) Platform.KICK else Platform.TWITCH
    val number = if (index < Names.size) "" else "${index / Names.size + 1}"
    return testStream(
        platform,
        login = name.lowercase() + number,
        displayName = name + number,
        viewers = 42_000L / (index + 1) + index,
        title = "Full run with no saves",
        category = Category(platform, "$index", category, boxArtUrl = null),
        startedAt = NOW - (225 - index % 7 * 31).minutes,
    ).copy(
        thumbnailUrl = "https://pictures.invalid/$index.jpg",
        avatarUrl = "https://pictures.invalid/${index + 3}.jpg",
    )
}

internal fun card(index: Int): TvSpot = TvSpot.Card(channel(index).key)

internal fun live(
    count: Int = 40,
    filter: PlatformFilter = PlatformFilter.ALL,
    page: LivePage = LivePage.Channels(notResponding = null),
    canLoadMore: Boolean = true,
    streams: List<Stream> = List(count, ::channel),
): TopLiveUiState =
    TopLiveUiState(
        filter = filter,
        streams = streams,
        slices = emptyMap(),
        canLoadMore = canLoadMore,
        loadingMore = false,
        page = page,
    )

/** A list with nothing in it, for one of the pages that stand instead. */
internal fun noList(
    page: LivePage,
    filter: PlatformFilter = PlatformFilter.ALL,
): TopLiveUiState = live(0, filter, page, canLoadMore = false)
