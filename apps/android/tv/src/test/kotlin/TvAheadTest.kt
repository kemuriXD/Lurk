package io.github.kemurixd.lurk.android.tv

import io.github.kemurixd.lurk.android.tv.spotlight.ShelfContent
import io.github.kemurixd.lurk.android.tv.spotlight.Shelves
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which cards of a list are built at once, and in which order the others follow. */
class TvAheadTest {
    private fun IntRange.stepsTo(wanted: IntRange) = generateSequence(this) { it.nearer(wanted) }.take(40)

    @Test
    fun whatCanBeSeenIsThereAtOnce() {
        assertEquals(0..11, IntRange.EMPTY.takingIn(seen = 0..11, wanted = 0..19, spare = 4))
        assertEquals(0..23, (0..19).takingIn(seen = 12..23, wanted = 4..31, spare = 4))
    }

    @Test
    fun whatIsNoLongerWantedStaysAWhileButNotForLong() {
        assertEquals(8..35, (8..35).takingIn(seen = 20..31, wanted = 12..39, spare = 4))
        assertEquals(8..35, (4..35).takingIn(seen = 20..31, wanted = 12..39, spare = 4))
    }

    @Test
    fun aLeapLeavesNothingInBetween() {
        assertEquals(0..11, (40..67).takingIn(seen = 0..11, wanted = 0..19, spare = 4))
        assertEquals(40..51, (0..19).takingIn(seen = 40..51, wanted = 32..59, spare = 4))
    }

    @Test
    fun aRowOutOfSightAsksForNothingAtOnce() {
        assertEquals(IntRange.EMPTY, IntRange.EMPTY.takingIn(seen = IntRange.EMPTY, wanted = 0..6, spare = 1))
        assertEquals(0..6, (0..6).takingIn(seen = IntRange.EMPTY, wanted = 0..6, spare = 1))
    }

    @Test
    fun theOthersComeOneByOneFromBelowFirst() {
        val steps = (8..19).stepsTo(4..23).toList()
        assertEquals(listOf(8..19, 8..20, 8..21, 8..22, 8..23, 7..23, 6..23), steps.take(7))
        assertEquals(4..23, steps.last())
    }

    @Test
    fun everyRangeEndsAtWhatIsWantedOneCardAtATime() {
        listOf(IntRange.EMPTY, 0..11, 10..20, 0..35, 30..32).forEach { from ->
            val steps = from.stepsTo(4..23).toList()
            assertEquals("from $from", 4..23, steps.last())
            assertTrue("from $from", steps.zipWithNext().all { (a, b) -> b.count() - a.count() in -1..1 })
        }
        assertEquals(IntRange.EMPTY, (3..5).stepsTo(IntRange.EMPTY).last())
    }

    /** A card asks for its picture when it is built, so what the next press shows has to be built before it. */
    @Test
    fun picturesAreAskedForBeforeTheirCardsComeIntoView() {
        val ids = List(30) { "c$it" }
        val row = Shelves().update(listOf(ShelfContent("r", ids)))
        ids.indices.zipWithNext().forEach { (now, next) ->
            val drawn = row.focus("r", ids[now]).rows[0].drawn
            val seen = row.focus("r", ids[next]).rows[0].seen
            assertTrue("$seen is not in $drawn", seen.all { it in drawn })
        }

        val grid = RowScroll().update(ids)
        (0 until 30 - RowScroll.COLUMNS).forEach {
            val drawn = grid.focus(ids[it]).drawn
            val seen = grid.focus(ids[it + RowScroll.COLUMNS]).seen
            assertTrue("$seen is not in $drawn", seen.all { card -> card in drawn })
        }
    }
}
