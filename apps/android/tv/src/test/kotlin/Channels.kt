package io.github.kemurixd.lurk.android.tv

import io.github.kemurixd.lurk.android.tv.spotlight.SpotlightPage
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.SpotlightIntent
import io.github.kemurixd.lurk.feature.browse.SpotlightRow
import io.github.kemurixd.lurk.feature.browse.SpotlightUiState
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

/** A row of Spotlight. Without a [category] it is the first one, and with no [streams] it is on its way. */
internal fun row(
    category: String?,
    streams: List<Stream>,
): SpotlightRow =
    SpotlightRow(
        id = category?.let { "category:${it.lowercase()}" } ?: "live",
        category = category,
        streams = streams,
        loading = streams.isEmpty(),
    )

/** The rows of a Spotlight that has been open for a while: twenty channels each, and different ones in every row. */
internal val SpotlightRows: List<SpotlightRow> =
    listOf(null, "Just Chatting", "Chess", "Garden Days", "Star Cartographer", "Lantern Keep")
        .mapIndexed { index, category -> row(category, List(20) { channel(index * 20 + it) }) }

internal fun spotlight(
    rows: List<SpotlightRow> = SpotlightRows,
    picked: Stream? = rows.firstOrNull()?.streams?.firstOrNull(),
    page: LivePage = LivePage.Channels(notResponding = null),
): SpotlightUiState = SpotlightUiState(picked, rows, page)

/** Spotlight before anything is known, or with a message instead of its rows. */
internal fun noSpotlight(page: LivePage): SpotlightUiState = spotlight(rows = emptyList(), page = page)

/** Spotlight as the app starts with it. */
internal fun noSpotlight(onIntent: (SpotlightIntent) -> Unit = {}): SpotlightPage =
    SpotlightPage(noSpotlight(LivePage.Loading), onIntent)

/** Card [index] of row [row]. */
internal fun inRow(
    row: Int,
    index: Int,
): TvSpot = TvSpot.InRow(SpotlightRows[row].id, SpotlightRows[row].streams[index].key)
