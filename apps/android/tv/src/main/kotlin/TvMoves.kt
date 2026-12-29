package io.github.kemurixd.lurk.android.tv

import io.github.kemurixd.lurk.feature.common.PlatformFilter

/**
 * Where one press on the remote takes the focus, or null where there is nothing that way.
 *
 * The menu is left of everything and is entered at the current place. To its right is the page, whatever is drawn at
 * the height of the menu's line. What isn't ready is skipped.
 */
internal fun TvModel.next(way: TvMove): TvSpot? =
    when (val from = focused) {
        is TvSpot.Menu -> inMenu(from.place, way)
        TvSpot.LiveChannels, is TvSpot.Filter -> inHeader(from, way)
        is TvSpot.Card -> grid.neighbour(way)?.let(TvSpot::Card) ?: beyondGrid(way)
        TvSpot.Watch, is TvSpot.InRow -> spotlight.next(way) ?: toMenu(way)
        TvSpot.TryAgain -> if (place == TvPlace.SPOTLIGHT) spotlight.next(way) ?: toMenu(way) else inMessage(way)
        TvSpot.Loading, TvSpot.Answer -> if (hasHeader && way == TvMove.UP) TvSpot.LiveChannels else toMenu(way)
        TvSpot.BrowseLive -> toMenu(way)
    }

private val TvModel.hasHeader: Boolean get() = place == TvPlace.BROWSE

private fun TvModel.inMenu(
    at: TvPlace,
    way: TvMove,
): TvSpot? {
    val ready = TvPlace.entries.filter { it.isReady }
    return when (way) {
        TvMove.UP -> ready.getOrNull(ready.indexOf(at) - 1)?.let(TvSpot::Menu)
        TvMove.DOWN -> ready.getOrNull(ready.indexOf(at) + 1)?.let(TvSpot::Menu)
        TvMove.RIGHT -> onPage
        TvMove.LEFT -> null
    }
}

/** The page tab and the filters, from left to right. */
private val Header = listOf(TvSpot.LiveChannels) + PlatformFilter.entries.map(TvSpot::Filter)

private fun TvModel.inHeader(
    from: TvSpot,
    way: TvMove,
): TvSpot? =
    when (way) {
        TvMove.UP -> null
        TvMove.DOWN -> if (message == null) below(from) else TvSpot.TryAgain
        TvMove.LEFT -> Header.getOrNull(Header.indexOf(from) - 1) ?: toMenu(way)
        TvMove.RIGHT -> Header.getOrNull(Header.indexOf(from) + 1)
    }

/** The first column that has the filters above it. */
private const val UNDER_FILTERS = RowScroll.COLUMNS - 1

/**
 * The page tab belongs to the left and the middle column and the filters to the right one. The card the focus came from
 * gets it back if it is on that side; otherwise it goes to the nearest one there.
 */
private fun TvModel.below(from: TvSpot): TvSpot {
    if (home !is TvSpot.Card) return home
    val column = grid.index % RowScroll.COLUMNS
    val nearest =
        if (from == TvSpot.LiveChannels) {
            column.coerceAtMost(UNDER_FILTERS - 1)
        } else {
            column.coerceAtLeast(UNDER_FILTERS)
        }
    val place = (grid.top * RowScroll.COLUMNS + nearest).coerceAtMost(grid.ids.lastIndex)
    return TvSpot.Card(grid.ids[place])
}

private fun TvModel.beyondGrid(way: TvMove): TvSpot? =
    when {
        way != TvMove.UP -> toMenu(way)
        message != null -> TvSpot.TryAgain
        grid.index % RowScroll.COLUMNS < UNDER_FILTERS -> TvSpot.LiveChannels
        else -> TvSpot.Filter(live.filter)
    }

/** The message stands between the header and the first row, and is passed on the way up and down. */
private fun TvModel.inMessage(way: TvMove): TvSpot? =
    when (way) {
        TvMove.UP -> TvSpot.LiveChannels
        TvMove.DOWN -> home
        else -> toMenu(way)
    }

private fun TvModel.toMenu(way: TvMove): TvSpot? = if (way == TvMove.LEFT) TvSpot.Menu(place) else null
