package io.github.kemurixd.lurk.android.tv.spotlight

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.kemurixd.lurk.android.tv.TvMove
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.SpotlightIntent
import io.github.kemurixd.lurk.feature.browse.SpotlightUiState
import io.github.kemurixd.lurk.feature.common.key

/**
 * Where the viewer is in Spotlight: on Watch below the big channel, or in one of the rows. Watch counts as part of the
 * first row. The core decides which channel is the big one; it is told where the focus is.
 */
internal class SpotlightPage(
    state: SpotlightUiState,
    private val onIntent: (SpotlightIntent) -> Unit,
) {
    var state by mutableStateOf(state)
        private set
    var shelves by mutableStateOf(Shelves().update(state.shelves()))
        private set

    /** Whether the focus was in the rows last, and not on Watch. */
    private var isInRows by mutableStateOf(false)

    private var isOnMessage by mutableStateOf(false)

    /** The service that has nothing to show here because it doesn't respond. */
    val notResponding: Platform? get() = (state.page as? LivePage.Channels)?.notResponding

    val isAtFirstRow: Boolean get() = shelves.row == 0

    /** Where the focus stands on the page, or comes back to. */
    val spot: TvSpot
        get() =
            when (state.page) {
                LivePage.Loading -> TvSpot.Loading
                is LivePage.Channels -> spotAmongChannels
                else -> TvSpot.Answer
            }

    private val spotAmongChannels: TvSpot
        get() =
            when {
                isOnMessage -> TvSpot.TryAgain
                isInRows -> shelves.current?.spot ?: TvSpot.Watch
                else -> TvSpot.Watch
            }

    fun show(new: SpotlightUiState) {
        state = new
        if (notResponding == null) isOnMessage = false
        val updated = shelves.update(new.shelves())
        // While nobody is in the rows the first one is in place, also when it comes in above the others.
        shelves = if (isInRows) updated else updated.toFirstRow()
    }

    /** Whether this is there to be focused now. */
    fun stands(spot: TvSpot): Boolean =
        when (spot) {
            TvSpot.Watch -> state.page is LivePage.Channels
            is TvSpot.InRow -> state.page is LivePage.Channels && shelves.rows.any { it.has(spot) }
            else -> spot == this.spot
        }

    /** The focus is on [spot] now. */
    fun focus(spot: TvSpot) {
        isInRows = spot is TvSpot.InRow
        isOnMessage = spot == TvSpot.TryAgain
        when (spot) {
            is TvSpot.InRow -> {
                shelves = shelves.focus(spot.row, spot.card)
                onIntent(SpotlightIntent.Focus(spot.row, spot.card))
            }

            TvSpot.Watch, TvSpot.TryAgain -> {
                shelves = shelves.toFirstRow()
                // On no channel, so that none becomes the big one instead of the one that Watch belongs to.
                shelves.current?.let { onIntent(SpotlightIntent.Focus(it.id, stream = null)) }
            }

            else -> {
                Unit
            }
        }
    }

    /** Where one press leads from the focus, or null at an edge. A row is entered at the card where it was left. */
    fun next(way: TvMove): TvSpot? {
        if (isOnMessage) return TvSpot.Watch.takeIf { way == TvMove.DOWN }
        val shelf = shelves.current.takeIf { spot is TvSpot.InRow }
        return when (way) {
            TvMove.LEFT -> shelf?.at(shelf.index - 1)
            TvMove.RIGHT -> shelf?.at(shelf.index + 1)
            TvMove.UP -> above(shelf)
            TvMove.DOWN -> if (spot == TvSpot.Watch) shelves.current?.spot else below(shelf)
        }
    }

    /** The channel that a press on [spot] opens. */
    fun stream(spot: TvSpot): Stream? =
        when (spot) {
            TvSpot.Watch -> {
                state.picked
            }

            is TvSpot.InRow -> {
                state.rows
                    .firstOrNull { it.id == spot.row }
                    ?.streams
                    ?.firstOrNull { it.key == spot.card }
            }

            else -> {
                null
            }
        }

    fun toFirstRow() {
        shelves = shelves.toFirstRow()
    }

    /** As if the page had not been opened yet, with the first channel as the big one again. */
    fun startOver() {
        isInRows = false
        isOnMessage = false
        shelves = shelves.startOver()
        shelves.current?.let { onIntent(SpotlightIntent.Focus(it.id, it.focusedId)) }
    }

    /** The button of a message. Only everything can be asked for again here. */
    fun answer() = onIntent(SpotlightIntent.Refresh)

    /** Asks [platform] again. The core drops a second request while the first one runs. */
    fun tryAgain(platform: Platform) = onIntent(SpotlightIntent.Retry(platform))

    private fun above(shelf: Shelf?): TvSpot? =
        when {
            shelf != null -> shelves.rows.getOrNull(shelves.row - 1)?.spot ?: TvSpot.Watch
            notResponding != null -> TvSpot.TryAgain
            else -> null
        }

    private fun below(shelf: Shelf?): TvSpot? =
        if (shelf ==
            null
        ) {
            null
        } else {
            shelves.rows.getOrNull(shelves.row + 1)?.spot
        }
}

private fun SpotlightUiState.shelves() = rows.map { row -> ShelfContent(row.id, row.streams.map { it.key }) }

private val Shelf.spot: TvSpot get() = TvSpot.InRow(id, focusedId)

private fun Shelf.at(place: Int): TvSpot? = cards.getOrNull(place)?.let { TvSpot.InRow(id, it) }

private fun Shelf.has(spot: TvSpot.InRow): Boolean =
    id == spot.row && if (spot.card == null) cards.isEmpty() else spot.card in cards
