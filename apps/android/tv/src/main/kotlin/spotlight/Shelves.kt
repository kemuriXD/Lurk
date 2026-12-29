package io.github.kemurixd.lurk.android.tv.spotlight

import kotlin.math.abs

/** Rows drawn above and below the one in its place: enough for the next presses either way. */
private const val DRAWN_ROWS = 2

/** Cards drawn before those in view, and after them with the one that is cut by the edge of the screen. */
private const val DRAWN_BEFORE = 2
private const val DRAWN_AFTER = 3

/** One row of Spotlight as it arrives. [cards] is empty while the row is on its way. */
internal data class ShelfContent(
    val id: String,
    val cards: List<String>,
)

/**
 * One row and where the viewer is in it. [index] is the card that has the focus, or had it last in this row, and
 * [first] the one at the start. The cards stand still until the next one isn't wholly in view. [leapt] says that they
 * changed without a press, which isn't shown as a movement. While [isFresh] nobody has been in the row yet, and a new
 * order starts at its first card too.
 */
internal data class Shelf(
    val content: ShelfContent,
    val index: Int = 0,
    val first: Int = 0,
    val leapt: Boolean = false,
    private val isFresh: Boolean = true,
) {
    val id: String get() = content.id
    val cards: List<String> get() = content.cards

    /** Null while the row is on its way. */
    val focusedId: String? get() = cards.getOrNull(index)

    /** The cards to draw. */
    val drawn: IntRange
        get() = (first - DRAWN_BEFORE).coerceAtLeast(0) until (first + IN_VIEW + DRAWN_AFTER).coerceAtMost(cards.size)

    /** Those of them that can be seen while the row is in its place, with the one that is cut by the edge. */
    val seen: IntRange get() = first..(first + IN_VIEW).coerceAtMost(cards.lastIndex)

    fun focus(card: String): Shelf {
        val place = cards.indexOf(card)
        return if (place < 0) this else at(place).copy(leapt = false, isFresh = false)
    }

    /** The card with the focus keeps it wherever it is now. When it has gone, the one in its place takes over. */
    fun update(new: ShelfContent): Shelf {
        if (new == content) return this
        val same = if (isFresh) 0 else new.cards.indexOf(focusedId)
        val place = if (same >= 0) same else index.coerceIn(0, (new.cards.size - 1).coerceAtLeast(0))
        val updated = copy(content = new).at(place)
        return if (updated.first == first) updated else updated.copy(leapt = true)
    }

    fun startOver(): Shelf = Shelf(content, leapt = first > 0)

    private fun at(place: Int): Shelf =
        copy(index = place, first = first.coerceIn((place - IN_VIEW + 1).coerceAtLeast(0), place))

    companion object {
        /** How many cards of a row can be seen whole. */
        const val IN_VIEW = 4
    }
}

/**
 * The rows of Spotlight, one below the other. The row with the focus always comes to rest in the same place, and every
 * row down moves them all by the same step. [row] is the one in its place. [leapt] says that the rows got there in a
 * leap, which isn't shown as a movement: nothing is drawn on the way.
 */
internal data class Shelves(
    val rows: List<Shelf> = emptyList(),
    val row: Int = 0,
    val leapt: Boolean = false,
) {
    val current: Shelf? get() = rows.getOrNull(row)

    /** The rows to draw. */
    val drawn: List<Int> get() = rows.indices.filter { abs(it - row) <= DRAWN_ROWS }

    /** The focus has moved to a card, or with null to a row that is on its way. */
    fun focus(
        id: String,
        card: String?,
    ): Shelves {
        val place = rows.indexOfFirst { it.id == id }
        if (place < 0) return this
        val entered = if (card == null) rows[place] else rows[place].focus(card)
        return copy(
            rows = rows.toMutableList().also { it[place] = entered },
            row = place,
            leapt = leapt && place == row,
        )
    }

    /** Takes in new rows. The row with the focus keeps its place, and when it has gone, the one there takes over. */
    fun update(new: List<ShelfContent>): Shelves {
        if (new == rows.map { it.content }) return this
        val old = rows.associateBy { it.id }
        val updated = new.map { old[it.id]?.update(it) ?: Shelf(it) }
        val same = updated.indexOfFirst { it.id == current?.id }
        val place = if (same >= 0) same else row.coerceIn(0, (updated.size - 1).coerceAtLeast(0))
        return Shelves(updated, place, leapt = if (place == row) leapt else true)
    }

    /** Goes to the first row, at the card where it was left. */
    fun toFirstRow(): Shelves = if (row == 0) this else copy(row = 0, leapt = row > DRAWN_ROWS)

    fun startOver(): Shelves = Shelves(rows.map { it.startOver() }, leapt = true)
}
