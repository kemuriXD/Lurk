package io.github.kemurixd.lurk.android.tv

import android.app.Application
import android.graphics.Rect
import android.view.View
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

private const val FIRST_ROW = 92f
private const val STEP = 175f

/** One press down is one row, and the focused row always comes to rest in the same place. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class RowScrollTest {
    @get:Rule
    val compose = createComposeRule()

    private val tv = TvScreen(compose)

    private fun assertOnRow(row: Int) {
        tv.assertFocused(card(row * 4))
        assertEquals("the focused row", FIRST_ROW, tv.top(row * 4), 0.5f)
        assertEquals("the row below", FIRST_ROW + STEP, tv.top(row * 4 + 4), 0.5f)
    }

    @Test
    fun everyPressDownMovesTheListByOneRow() {
        tv.open(live(120))
        assertOnRow(0)
        (1..20).forEach { row ->
            tv.press(Key.DirectionDown)
            assertOnRow(row)
        }
        (19 downTo 15).forEach { row ->
            tv.press(Key.DirectionUp)
            assertOnRow(row)
        }
    }

    /** A screen reader draws its frame around what this says. It is worked out anew only when something is laid out. */
    @Test
    fun theSystemKnowsWhereTheFocusedCardHasComeToRest() {
        tv.open(live(120))
        val screen = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        assertEquals(FIRST_ROW, screen.topForAReader(0), 0.5f)
        listOf(1, 6, 26).forEach { row ->
            tv.press(Key.DirectionDown, times = row - tv.model.grid.row)
            compose.waitForIdle()
            assertEquals("row $row", FIRST_ROW, screen.topForAReader(row * 4), 0.5f)
        }
    }

    private fun View.topForAReader(index: Int): Float {
        val id = compose.onNodeWithTag(card(index).tag).fetchSemanticsNode().id
        val bounds = Rect()
        accessibilityNodeProvider.createAccessibilityNodeInfo(id)?.getBoundsInScreen(bounds)
        return with(compose.density) { bounds.top.toDp().value }
    }

    @Test
    fun fastPressesEachCount() {
        tv.open(live(120))
        tv.press(Key.DirectionDown, times = 5)
        assertOnRow(5)
        tv.press(Key.DirectionUp, times = 3)
        assertOnRow(2)
    }

    @Test
    fun aHeldKeyEndsWithTheFocusedRowUnderTheHeader() {
        tv.open(live(200))
        compose.onRoot().performKeyInput {
            keyDown(Key.DirectionDown)
            advanceEventTime(1_500)
            keyUp(Key.DirectionDown)
        }
        compose.waitForIdle()
        val row = tv.model.grid.row
        assertTrue("only $row rows", row in 10..40)
        assertOnRow(row)
    }

    @Test
    fun whileItMovesTheRowsOnScreenAreThere() {
        tv.open(live(120))
        compose.mainClock.autoAdvance = false
        repeat(12) {
            tv.press(Key.DirectionDown)
            compose.mainClock.advanceTimeBy(50)
            // Every part of the screen below the header has a row on it, however far the movement is behind.
            val tops = (0 until 120 step 4).mapNotNull { index -> runCatching { tv.top(index) }.getOrNull() }
            assertTrue("nothing at the top: $tops", tops.any { it <= FIRST_ROW })
            assertTrue("nothing at the bottom: $tops", tops.any { it >= FIRST_ROW + 2 * STEP })
        }
    }

    @Test
    fun atTheEndTheLastRowStopsWithOneRowAboveIt() {
        tv.open(live(38, canLoadMore = false))
        tv.press(Key.DirectionDown, times = 30)
        tv.assertFocused(card(36))
        assertEquals(FIRST_ROW + STEP, tv.top(36), 0.5f)
        assertEquals(FIRST_ROW, tv.top(32), 0.5f)

        tv.press(Key.DirectionUp)
        tv.assertFocused(card(32))
        assertEquals(FIRST_ROW, tv.top(32), 0.5f)
    }

    @Test
    fun onlyAFewCardsAreDrawnHoweverLongTheListIs() {
        tv.open(live(400))
        assertEquals(20, tv.drawnCards())
        tv.press(Key.DirectionDown, times = 50)
        assertEquals(28, tv.drawnCards())
    }

    /** Building a card takes a slow TV as long as several frames. */
    @Test
    fun aCardThatStaysOnThePageIsNotBuiltAgain() {
        tv.open(live(120))
        tv.press(Key.DirectionDown, times = 4)
        val before = (16 until 32).map { tv.built(card(it)) }
        assertTrue(before.none { it == null })

        tv.press(Key.DirectionDown)
        assertEquals(before, (16 until 32).map { tv.built(card(it)) })

        tv.press(Key.DirectionUp, times = 2)
        assertEquals(before, (16 until 32).map { tv.built(card(it)) })
    }

    @Test
    fun aCardThatMovesInARefreshedListIsNotBuiltAgain() {
        tv.open(live(120))
        tv.press(Key.DirectionDown, times = 4)
        val before = (20 until 28).map { tv.built(card(it)) }

        tv.show(live(streams = List(120, ::channel).let { it.drop(9).take(1) + it.take(9) + it.drop(10) }.drop(1)))

        assertEquals(before, (20 until 28).map { tv.built(card(it)) })
    }

    @Test
    fun aPressBuildsNothingOfTheRowsThatCannotBeSeenYet() {
        tv.open(live(120))
        tv.press(Key.DirectionDown, times = 4)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        var before = tv.drawnCards()

        tv.press(Key.DirectionDown)
        // The rows move for a quarter of a second.
        repeat(12) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals("frame $it", before, tv.drawnCards())
        }
        repeat(20) {
            compose.mainClock.advanceTimeByFrame()
            val now = tv.drawnCards()
            assertTrue("$before, then $now", abs(now - before) <= 1)
            before = now
        }
        assertEquals((12..39).toList(), (0 until 120).filter { tv.built(card(it)) != null })
    }

    @Test
    fun aListThatHasJustComeIsBuiltAsFarAsItCanBeSeenAndTheRestAfterwards() {
        compose.mainClock.autoAdvance = false
        tv.open(live(120))
        assertEquals(12, tv.drawnCards())

        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(20, tv.drawnCards())
    }
}
