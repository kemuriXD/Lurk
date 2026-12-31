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
        assertEquals(0, grid(120, on = 2).top)
        assertEquals(1, grid(120, on = 3).top)
        assertEquals(27, grid(120, on = 83).top)
        assertEquals(38, grid(120, on = 116).top)
        assertEquals(38, grid(120, on = 119).top)
        assertEquals(38, grid(118, on = 117).top)
        assertEquals(0, grid(3, on = 2).top)
        assertEquals(0, grid(6, on = 5).top)
    }

    @Test
    fun onlyWhatIsNearTheScreenIsDrawn() {
        assertEquals(0..14, grid(120, on = 0).drawn)
        assertEquals(33..53, grid(120, on = 40).drawn)
        assertEquals(108..117, grid(118, on = 117).drawn)
        assertTrue(RowScroll().drawn.isEmpty())
    }

    @Test
    fun theEndIsNearWithTwoRowsLeftBelow() {
        assertFalse(grid(40, on = 32).isNearEnd)
        assertTrue(grid(40, on = 33).isNearEnd)
    }

    @Test
    fun theFocusedChannelKeepsTheFocusWhereverANewListHasIt() {
        val before = grid(120, on = 40)

        val same = before.update(ids(0 until 160))
        assertEquals("c40", same.focusedId)
        assertEquals(13, same.top)

        val moved = before.update(ids(8 until 120))
        assertEquals("c40", moved.focusedId)
        assertEquals(10, moved.top)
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
        assertEquals("c1", far.focusedId)
        assertEquals(0, far.top)
        assertTrue(far.leapt)

        assertFalse(grid(120, on = 8).toFirstRow().leapt)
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
        val grid = grid(118, on = 4)
        assertEquals("c7", grid.neighbour(TvMove.DOWN))
        assertEquals("c1", grid.neighbour(TvMove.UP))
        assertEquals("c3", grid.neighbour(TvMove.LEFT))
        assertEquals("c5", grid.neighbour(TvMove.RIGHT))

        assertNull(grid(118, on = 2).neighbour(TvMove.UP))
        assertNull(grid(118, on = 3).neighbour(TvMove.LEFT))
        assertNull(grid(118, on = 5).neighbour(TvMove.RIGHT))
        assertNull(grid(118, on = 117).neighbour(TvMove.RIGHT))
        assertNull(grid(118, on = 117).neighbour(TvMove.DOWN))
    }

    @Test
    fun aShortLastRowIsReachedFromEveryColumn() {
        assertEquals("c117", grid(118, on = 115).neighbour(TvMove.DOWN))
        assertEquals("c117", grid(118, on = 116).neighbour(TvMove.DOWN))
        assertEquals("c118", grid(119, on = 116).neighbour(TvMove.DOWN))
        assertEquals("c117", grid(119, on = 114).neighbour(TvMove.DOWN))
    }

    private fun RowScroll.move(way: TvMove) = focus(checkNotNull(neighbour(way)))

    @Test
    fun pastAShortLastRowTheColumnIsStillTheSame() {
        val end = grid(119, on = 116).move(TvMove.DOWN)
        assertEquals("c118", end.focusedId)
        assertEquals("c116", end.move(TvMove.UP).focusedId)
        assertEquals("c122", end.update(ids(0 until 160)).move(TvMove.DOWN).focusedId)
        assertEquals("c2", end.toFirstRow().focusedId)

        // Moving along the row chooses a new one.
        assertEquals("c114", end.move(TvMove.LEFT).move(TvMove.UP).focusedId)
    }
}
