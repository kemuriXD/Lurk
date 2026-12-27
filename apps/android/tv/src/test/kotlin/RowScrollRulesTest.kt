package io.github.kemurixd.lurk.android.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which row stands under the header, for lists of any length. */
class RowScrollRulesTest {
    private fun ids(range: IntRange) = range.map { "c$it" }

    private fun grid(
        count: Int,
        on: Int,
    ) = RowScroll().update(ids(0 until count)).focus("c$on")

    @Test
    fun theRowWithTheFocusIsAtTheTopUntilTheLastTwoRows() {
        assertEquals(0, grid(120, on = 3).top)
        assertEquals(1, grid(120, on = 4).top)
        assertEquals(20, grid(120, on = 83).top)
        assertEquals(28, grid(120, on = 115).top)
        assertEquals(28, grid(120, on = 119).top)
        assertEquals(28, grid(118, on = 117).top)
        assertEquals(0, grid(3, on = 2).top)
        assertEquals(0, grid(6, on = 5).top)
    }

    @Test
    fun onlyWhatIsNearTheScreenIsDrawn() {
        assertEquals(0..19, grid(120, on = 0).drawn)
        assertEquals(32..59, grid(120, on = 40).drawn)
        assertEquals(104..117, grid(118, on = 117).drawn)
        assertTrue(RowScroll().drawn.isEmpty())
    }

    @Test
    fun theEndIsNearWithTwoRowsLeftBelow() {
        assertFalse(grid(40, on = 27).isNearEnd)
        assertTrue(grid(40, on = 28).isNearEnd)
    }

    @Test
    fun theFocusedChannelKeepsTheFocusWhereverANewListHasIt() {
        val before = grid(120, on = 40)

        val same = before.update(ids(0 until 160))
        assertEquals("c40", same.focusedId)
        assertEquals(10, same.top)

        val moved = before.update(ids(8 until 120))
        assertEquals("c40", moved.focusedId)
        assertEquals(8, moved.top)
        assertTrue(moved.leapt)
    }

    @Test
    fun whenItHasGoneTheOneInItsPlaceTakesOver() {
        val before = grid(40, on = 9)

        assertEquals("c10", before.update(ids(0 until 40) - "c9").focusedId)
        assertEquals("c4", before.update(ids(0 until 5)).focusedId)
        assertEquals(0, before.update(ids(0 until 5)).top)
        assertNull(before.update(emptyList()).focusedId)
        assertEquals("c0", before.update(emptyList()).update(ids(0 until 40)).focusedId)
    }

    @Test
    fun theFirstRowIsReachedInTheSameColumnAndFromAfarInALeap() {
        val far = grid(120, on = 82).toFirstRow()
        assertEquals("c2", far.focusedId)
        assertEquals(0, far.top)
        assertTrue(far.leapt)

        assertFalse(grid(120, on = 9).toFirstRow().leapt)
        assertFalse(far.focus("c6").leapt)
    }

    @Test
    fun aNewListStartsAtItsFirstChannel() {
        val fresh = grid(120, on = 82).startOver()

        assertEquals("c0", fresh.focusedId)
        assertEquals(0, fresh.top)
    }

    @Test
    fun theNextCardIsBesideOrBelowAndAtAnEdgeThereIsNone() {
        val grid = grid(118, on = 5)
        assertEquals("c9", grid.neighbour(TvMove.DOWN))
        assertEquals("c1", grid.neighbour(TvMove.UP))
        assertEquals("c4", grid.neighbour(TvMove.LEFT))
        assertEquals("c6", grid.neighbour(TvMove.RIGHT))

        assertNull(grid(118, on = 2).neighbour(TvMove.UP))
        assertNull(grid(118, on = 4).neighbour(TvMove.LEFT))
        assertNull(grid(118, on = 7).neighbour(TvMove.RIGHT))
        assertNull(grid(118, on = 117).neighbour(TvMove.RIGHT))
        assertNull(grid(118, on = 117).neighbour(TvMove.DOWN))
    }

    @Test
    fun aShortLastRowIsReachedFromEveryColumn() {
        assertEquals("c117", grid(118, on = 115).neighbour(TvMove.DOWN))
        assertEquals("c116", grid(118, on = 112).neighbour(TvMove.DOWN))
    }

    private fun RowScroll.move(way: TvMove) = focus(checkNotNull(neighbour(way)))

    @Test
    fun pastAShortLastRowTheColumnIsStillTheSame() {
        val end = grid(118, on = 115).move(TvMove.DOWN)
        assertEquals("c117", end.focusedId)
        assertEquals("c115", end.move(TvMove.UP).focusedId)
        assertEquals("c123", end.update(ids(0 until 160)).move(TvMove.DOWN).focusedId)
        assertEquals("c3", end.toFirstRow().focusedId)

        // Moving along the row chooses a new one.
        assertEquals("c112", end.move(TvMove.LEFT).move(TvMove.UP).focusedId)
    }
}
