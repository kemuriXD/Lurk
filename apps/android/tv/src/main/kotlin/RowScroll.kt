package io.github.kemurixd.lurk.android.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt

/** How long a list takes to move by one step. */
internal const val STEP_MILLIS = 250

/** Rows drawn beyond the screen: enough for what still moves away and for the next presses either way. */
private const val DRAWN_ABOVE = 2
private const val DRAWN_BELOW = 4

/** Rows that can be seen below the top one, the last of them only in part. */
private const val SEEN_BELOW = 2

/** How many rows before the end of what is loaded the next page is asked for. */
private const val NEAR_END = 3

/** From how far down the way to the first row is not shown as a movement. */
private const val LEAP = 2

/**
 * A grid that scrolls by whole rows. The row with the focus always comes to rest right under the header, and every row
 * down moves the grid by the same step. At its end the grid stops while the last row still has one above it.
 *
 * [index] is the card that has the focus, or had it last, and [top] the row under the header. [leapt] says that the
 * grid got there in a leap, which isn't shown as a movement: nothing is drawn on the way. While [fresh] the list has
 * only just been opened, and a new one starts at its first card too.
 *
 * [column] is the one the viewer moves in. Past a last row that is too short for it the focus comes back to it.
 */
internal data class RowScroll(
    val ids: List<String> = emptyList(),
    val index: Int = 0,
    val top: Int = 0,
    val leapt: Boolean = false,
    private val fresh: Boolean = true,
    private val column: Int = 0,
) {
    private val rows: Int get() = (ids.size + COLUMNS - 1) / COLUMNS
    val row: Int get() = index / COLUMNS
    val focusedId: String? get() = ids.getOrNull(index)
    val isAtFirstRow: Boolean get() = row == 0

    /** Whether the end of what is loaded is near. */
    val isNearEnd: Boolean get() = row + NEAR_END >= rows

    /** The cards to draw. */
    val drawn: IntRange get() = cards(top - DRAWN_ABOVE, top + DRAWN_BELOW)

    /** Those of them that can be seen once the grid has come to rest. */
    val seen: IntRange get() = cards(top, top + SEEN_BELOW)

    /** The focus has moved to a card. */
    fun focus(id: String): RowScroll {
        val place = ids.indexOf(id)
        if (place < 0) return this
        val isShortRow = place == ids.lastIndex && place / COLUMNS != row && place % COLUMNS < column
        return at(place).copy(fresh = false, column = if (isShortRow) column else place % COLUMNS)
    }

    /**
     * Takes in a new list. The card with the focus keeps it wherever it is now, and when it has gone, the one in its
     * place takes over.
     */
    fun update(new: List<String>): RowScroll {
        if (new == ids) return this
        val same = if (fresh) 0 else new.indexOf(focusedId)
        val place = if (same >= 0) same else index.coerceIn(0, (new.size - 1).coerceAtLeast(0))
        val updated = copy(ids = new)
        val moved = if (place == index) updated else updated.copy(column = place % COLUMNS)
        return when {
            place / COLUMNS != row || top >= updated.rows -> moved.at(place, leaping = true)
            else -> moved.copy(index = place)
        }
    }

    /** Goes to the first row, in the same column. */
    fun toFirstRow(): RowScroll = at(column.coerceAtMost(ids.lastIndex.coerceAtLeast(0)), leaping = row > LEAP)

    fun startOver(): RowScroll = at(0, leaping = true).copy(fresh = true, column = 0)

    /** The card one press away, or null at the edge. A last row that isn't full is reached from every column. */
    fun neighbour(move: TvMove): String? {
        val at = index % COLUMNS
        val next =
            when (move) {
                TvMove.UP -> (row - 1) * COLUMNS + column
                TvMove.DOWN -> if (row + 1 < rows) ((row + 1) * COLUMNS + column).coerceAtMost(ids.lastIndex) else -1
                TvMove.LEFT -> if (at > 0) index - 1 else -1
                TvMove.RIGHT -> if (at < COLUMNS - 1) index + 1 else -1
            }
        return ids.getOrNull(next)
    }

    private fun cards(
        firstRow: Int,
        lastRow: Int,
    ): IntRange = (firstRow * COLUMNS).coerceAtLeast(0) until ((lastRow + 1) * COLUMNS).coerceAtMost(ids.size)

    private fun at(
        place: Int,
        leaping: Boolean = false,
    ): RowScroll {
        val next = (place / COLUMNS).coerceAtMost(rows - 2).coerceAtLeast(0)
        return copy(index = place, top = next, leapt = if (next == top) leapt else leaping)
    }

    companion object {
        const val COLUMNS = 4
    }
}

/**
 * Moves the rows of [grid], which are [step] apart, so that its top row stands where the first one would. The way there
 * is shown unless the grid leapt. The rows are only placed anew on the way, neither composed nor measured. Moving just
 * their layer would be less still, but the system isn't told of that, and a screen reader would look for the cards
 * where they were.
 */
@Composable
internal fun Modifier.rowScroll(
    grid: RowScroll,
    step: Dp,
): Modifier {
    val rows = rememberSlide(grid.top, grid.leapt, within = DRAWN_BELOW)
    return offset { IntOffset(0, -(rows() * step.toPx()).roundToInt()) }
}

/**
 * How many steps something has moved on its way to [to]. The way there is shown unless it [leapt], or has more than
 * [within] steps to go: there is nothing drawn that far away. To be read while placing or drawing.
 */
@Composable
internal fun rememberSlide(
    to: Int,
    leapt: Boolean,
    within: Int,
): () -> Float {
    val target = to.toFloat()
    val shown = remember { Animatable(target) }
    LaunchedEffect(target, leapt) {
        // A leap may have been followed by a step before it was shown.
        if (leapt || abs(shown.value - target) > within) {
            shown.snapTo(target)
        } else {
            shown.animateTo(target, tween(STEP_MILLIS, easing = LinearOutSlowInEasing))
        }
    }
    return remember(target, leapt) { { if (leapt) target else shown.value } }
}
