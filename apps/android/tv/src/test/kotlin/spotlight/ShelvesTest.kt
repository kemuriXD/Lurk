package io.github.kemurixd.lurk.android.tv.spotlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which row is in its place, and which card at the start of a row. */
class ShelvesTest {
    private fun cards(range: IntRange) = range.map { "c$it" }

    private fun rows(
        count: Int = 6,
        cards: List<String> = cards(0..19),
    ) = List(count) { ShelfContent("r$it", cards) }

    private val shelves = Shelves().update(rows())

    @Test
    fun aRowStandsStillUntilTheNextCardIsNotWhollyInView() {
        val firsts =
            (0..6).runningFold(shelves) { all, card -> all.focus("r0", "c$card") }.map { it.rows[0].first }
        assertEquals(listOf(0, 0, 0, 0, 1, 2, 3, 4), firsts)

        val back = shelves.focus("r0", "c6").focus("r0", "c3")
        assertEquals(3, back.rows[0].first)
        assertEquals(2, back.focus("r0", "c2").rows[0].first)
        assertEquals(17, shelves.focus("r0", "c19").rows[0].first)
    }

    @Test
    fun onlyWhatIsNearTheScreenIsDrawn() {
        assertEquals(listOf(0, 1, 2), shelves.drawn)
        assertEquals(listOf(1, 2, 3, 4, 5), shelves.focus("r3", "c0").drawn)
        assertEquals(0..5, shelves.rows[0].drawn)
        assertEquals(6..13, shelves.focus("r0", "c10").rows[0].drawn)
        assertEquals(15..19, shelves.focus("r0", "c19").rows[0].drawn)
        assertTrue(Shelves().drawn.isEmpty())
        assertTrue(Shelf(ShelfContent("r", emptyList())).drawn.isEmpty())
    }

    @Test
    fun eachRowKeepsItsPlace() {
        val moved = shelves.focus("r0", "c7").focus("r1", "c2").focus("r2", "c0")
        assertEquals(2, moved.row)
        assertEquals(listOf("c7", "c2", "c0", "c0"), moved.rows.take(4).map { it.focusedId })
    }

    @Test
    fun aCardOrRowThatIsNotThereChangesNothing() {
        assertEquals(shelves, shelves.focus("r9", "c0"))
        assertEquals("c0", shelves.focus("r0", "c99").rows[0].focusedId)
    }

    @Test
    fun aFocusedChannelKeepsTheFocusWhereverANewRowHasIt() {
        val before = shelves.focus("r1", "c6")

        val grown = before.update(rows(cards = cards(0..25)))
        assertEquals("c6", grown.current?.focusedId)
        assertFalse(grown.rows[1].leapt)

        val moved = before.update(rows(cards = cards(5..19)))
        assertEquals("c6", moved.current?.focusedId)
        assertEquals(1, moved.rows[1].first)
        assertTrue(moved.rows[1].leapt)
        assertFalse(moved.focus("r1", "c7").rows[1].leapt)
    }

    @Test
    fun whenAChannelHasGoneTheOneInItsPlaceTakesOver() {
        val before = shelves.focus("r0", "c19")
        assertEquals("c18", before.update(rows(cards = cards(0..18))).current?.focusedId)
        assertEquals(
            "c4",
            shelves
                .focus("r0", "c3")
                .update(rows(cards = cards(0..19) - "c3"))
                .current
                ?.focusedId,
        )
        assertNull(before.update(rows(cards = emptyList())).current?.focusedId)
    }

    @Test
    fun aRowNobodyHasBeenInStartsAtItsFirstChannel() {
        val before = shelves.focus("r0", "c2")
        val after = before.update(rows(cards = cards(0..19).reversed()))
        assertEquals("c2", after.rows[0].focusedId)
        assertEquals("c19", after.rows[1].focusedId)
    }

    @Test
    fun whenRowsComeAndGoTheOneWithTheFocusStaysInItsPlace() {
        val before = shelves.focus("r2", "c1")

        val without = before.update(rows().drop(1))
        assertEquals("r2", without.current?.id)
        assertEquals(1, without.row)
        assertTrue(without.leapt)

        val gone = before.update(rows() - rows()[2])
        assertEquals("r3", gone.current?.id)
        assertEquals("r1", before.update(rows(2)).current?.id)
        assertNull(before.update(emptyList()).current)
    }

    @Test
    fun theFirstRowIsReachedWhereItWasLeftAndFromAfarInALeap() {
        val near = shelves.focus("r0", "c5").focus("r2", "c0").toFirstRow()
        assertEquals("c5", near.current?.focusedId)
        assertFalse(near.leapt)

        val far = shelves.focus("r3", "c0").toFirstRow()
        assertEquals(0, far.row)
        assertTrue(far.leapt)
        assertFalse(far.focus("r1", "c0").leapt)
    }

    @Test
    fun startedOverEverythingIsAtItsBeginning() {
        val again = shelves.focus("r0", "c9").focus("r3", "c5").startOver()
        assertEquals(0, again.row)
        assertEquals(List(6) { 0 }, again.rows.map { it.first })
        assertEquals("c19", again.update(rows(cards = cards(0..19).reversed())).current?.focusedId)
    }
}
