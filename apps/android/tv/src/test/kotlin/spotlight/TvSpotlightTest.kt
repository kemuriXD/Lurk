package io.github.kemurixd.lurk.android.tv.spotlight

import android.app.Application
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import io.github.kemurixd.lurk.android.tv.SpotlightRows
import io.github.kemurixd.lurk.android.tv.TV
import io.github.kemurixd.lurk.android.tv.TvPlace
import io.github.kemurixd.lurk.android.tv.TvScreen
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.channel
import io.github.kemurixd.lurk.android.tv.inRow
import io.github.kemurixd.lurk.android.tv.noSpotlight
import io.github.kemurixd.lurk.android.tv.row
import io.github.kemurixd.lurk.android.tv.spotlight
import io.github.kemurixd.lurk.android.tv.tag
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.SpotlightIntent
import io.github.kemurixd.lurk.feature.common.key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** Where the pictures of the row in its place are, and the next one below it. */
private const val ROW = 331f
private const val STEP = 248f

/** Spotlight worked by the keys of a remote. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvSpotlightTest {
    @get:Rule
    val compose = createComposeRule()

    private val tv = TvScreen(compose)

    private fun assertBig(index: Int) {
        val stream = channel(index)
        compose.onNodeWithTag("pick").assertTextEquals(stream.displayName)
        compose.onNodeWithTag(TvSpot.Watch.tag).assertExists()
        compose.onNodeWithContentDescription("Watch ${stream.displayName}").assertExists()
    }

    private fun drawn(row: Int) =
        (0 until 20).count {
            compose
                .onAllNodesWithTag(inRow(row, it).tag, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

    @Test
    fun itOpensOnWatchAndOnePressPlaysTheBigChannel() {
        tv.openSpotlight()
        tv.assertFocused(TvSpot.Watch)
        assertBig(0)
        compose.onNodeWithText("Go to channel").assertIsNotEnabled()
        tv.press(Key.DirectionRight)
        tv.assertFocused(TvSpot.Watch)

        val watched = mutableListOf<Stream>()
        tv.model.onWatch = watched::add
        tv.press(Key.DirectionCenter)
        assertEquals(listOf(channel(0)), watched)
    }

    @Test
    fun aPressOnACardPlaysThatOne() {
        tv.openSpotlight()
        tv.press(Key.DirectionDown)
        tv.press(Key.DirectionRight, times = 2)
        val watched = mutableListOf<Stream>()
        tv.model.onWatch = watched::add
        tv.press(Key.DirectionCenter)
        assertEquals(listOf(channel(2)), watched)
    }

    @Test
    fun everyPressDownIsOneRowAndTheRowWithTheFocusStaysInItsPlace() {
        tv.openSpotlight()
        assertEquals(ROW, tv.top(inRow(0, 0)), 0.5f)
        tv.press(Key.DirectionDown)
        (0..4).forEach { row ->
            tv.assertFocused(inRow(row, 0))
            assertEquals("row $row", ROW, tv.top(inRow(row, 0)), 0.5f)
            assertEquals("below row $row", ROW + STEP, tv.top(inRow(row + 1, 0)), 0.5f)
            tv.press(Key.DirectionDown)
        }
        tv.press(Key.DirectionUp, times = 3)
        assertEquals(ROW, tv.top(inRow(2, 0)), 0.5f)
        tv.press(Key.DirectionUp, times = 3)
        tv.assertFocused(TvSpot.Watch)
        assertEquals(ROW, tv.top(inRow(0, 0)), 0.5f)
    }

    /** Measured in the picture, from the lowest letter to the line around the lifted card. */
    @Test
    fun theTitleOfARowKeepsClearOfTheChosenCardAndOfWatch() {
        tv.openSpotlight()
        val watch =
            compose
                .onNodeWithTag(TvSpot.Watch.tag)
                .getUnclippedBoundsInRoot()
                .bottom.value
        listOf("Live now", "Just Chatting", "Chess").forEachIndexed { row, title ->
            tv.press(Key.DirectionDown)
            tv.assertFocused(inRow(row, 0))
            val bright = brightBetween(watch + 2, ROW)
            // The line is the last of them. A dot on an "i" stands apart from the rest of the title.
            val toCard = bright.last().start - bright[bright.lastIndex - 1].endInclusive
            val toWatch = bright.first().start - watch
            assertTrue("$title: $toCard dp to the card", toCard in 11f..15f)
            assertTrue("$title: $toWatch dp to Watch", toWatch >= 20f)
        }
    }

    /** The bright stripes across the start of a row, from top to bottom in dp. */
    private fun brightBetween(
        top: Float,
        bottom: Float,
    ): List<ClosedFloatingPointRange<Float>> {
        val picture = compose.onRoot().captureToImage().toPixelMap()
        val scale = compose.density.density
        val columns = (120 * scale).toInt()..(230 * scale).toInt()
        val bright =
            ((top * scale).toInt()..(bottom * scale).toInt()).filter { y ->
                columns.any { x -> picture[x, y].luminance() > 0.3f }
            }
        val starts = bright.filter { it - 1 !in bright }
        val ends = bright.filter { it + 1 !in bright }.map { it + 1 }
        return starts.zip(ends) { start, end -> start / scale..end / scale }
    }

    @Test
    fun noTitleOfTheNextRowIsInView() {
        tv.openSpotlight()
        tv.press(Key.DirectionDown)
        listOf("Just Chatting", "Chess").forEach { next ->
            val title = compose.onAllNodesWithText(next).fetchSemanticsNodes().filter { it.isHeading }
            assertEquals(next, 1, title.size)
            val top =
                with(compose.density) {
                    title
                        .single()
                        .positionInRoot.y
                        .toDp()
                }
            assertTrue("$next at $top", top >= 540.dp)
            tv.press(Key.DirectionDown)
        }
    }

    private val SemanticsNode.isHeading get() = config.contains(SemanticsProperties.Heading)

    @Test
    fun aRowIsPassedToItsEndAndOnlyWhatIsNearIsDrawn() {
        tv.openSpotlight()
        tv.press(Key.DirectionDown)
        assertEquals(6, drawn(0))
        compose.onRoot().performKeyInput {
            keyDown(Key.DirectionRight)
            advanceEventTime(2_500)
            keyUp(Key.DirectionRight)
        }
        tv.assertFocused(inRow(0, 19))
        assertEquals(ROW, tv.top(inRow(0, 19)), 0.5f)
        assertTrue("${drawn(0)} cards", drawn(0) <= 9)
        // The last card ends at the margin, beside the two before it.
        assertEquals(112f + 2 * 272f, tv.left(inRow(0, 19)), 0.5f)
        assertEquals(112f, tv.left(inRow(0, 17)), 0.5f)
    }

    /** The core decides after a pause. Until then, and without a press, the big channel is the same. */
    @Test
    fun theBigChannelChangesOnlyWhenTheCoreSaysSo() {
        tv.openSpotlight()
        tv.press(Key.DirectionDown)
        tv.press(Key.DirectionRight, times = 3)
        assertBig(0)
        assertEquals(SpotlightIntent.Focus("live", channel(3).key), tv.askedOfSpotlight.last())
        tv.showSpotlight(spotlight(picked = channel(3)))
        assertBig(3)
        val asked = tv.askedOfSpotlight.size
        compose.mainClock.advanceTimeBy(120_000)
        assertBig(3)
        assertEquals(asked, tv.askedOfSpotlight.size)
    }

    @Test
    fun theRowsAreNamedAndOneOnItsWayHasItsShape() {
        tv.openSpotlight(spotlight(listOf(SpotlightRows[0], row("Slow Travel", emptyList()))))
        compose.onNodeWithText("Popular now").assertExists()
        compose.onNodeWithText("Live now").assertExists()
        compose.onNodeWithText("Slow Travel").assertExists()
        tv.press(Key.DirectionDown, times = 2)
        tv.assertFocused(TvSpot.InRow("category:slow travel", card = null))
        val streams = SpotlightRows[1].streams
        tv.showSpotlight(spotlight(listOf(SpotlightRows[0], row("Slow Travel", streams))))
        tv.assertFocused(TvSpot.InRow("category:slow travel", streams[0].key))
    }

    @Test
    fun everyPageHasSomethingFocused() {
        tv.openSpotlight(noSpotlight(LivePage.Loading))
        tv.assertFocused(TvSpot.Loading)
        listOf(LivePage.Offline, LivePage.NotResponding(null), LivePage.Quiet(null, null)).forEach {
            tv.showSpotlight(noSpotlight(it))
            tv.assertFocused(TvSpot.Answer)
        }
        tv.press(Key.DirectionCenter)
        assertEquals(listOf<SpotlightIntent>(SpotlightIntent.Refresh), tv.askedOfSpotlight)
        tv.press(Key.DirectionLeft)
        tv.assertFocused(TvSpot.Menu(TvPlace.SPOTLIGHT))
    }

    @Test
    fun inSpotlightItGoesToWatch() {
        tv.openSpotlight()
        val row = tv.top(inRow(0, 0))
        tv.showSpotlight(spotlight(page = LivePage.Channels(Platform.KICK)))
        compose.onNodeWithText("Kick isn't responding").assertExists()
        tv.assertFocused(TvSpot.Watch)
        assertEquals(row, tv.top(inRow(0, 0)), 0.5f)
        // In the middle of the screen, as on the other pages.
        val message = compose.onNodeWithTag("message").getUnclippedBoundsInRoot()
        assertEquals(17f, message.top.value, 0.5f)
        assertEquals(48f, message.height.value, 0.5f)
        assertEquals(480f, (message.left.value + message.right.value) / 2, 0.5f)

        tv.press(Key.DirectionUp)
        tv.assertFocused(TvSpot.TryAgain)
        tv.press(Key.DirectionCenter)
        assertEquals(SpotlightIntent.Retry(Platform.KICK), tv.askedOfSpotlight.last())
        tv.showSpotlight(spotlight())
        tv.assertFocused(TvSpot.Watch)
        compose.onNodeWithTag("message").assertDoesNotExist()
    }

    /** Building a card takes a slow TV as long as several frames. */
    @Test
    fun aCardThatStaysOnThePageIsNotBuiltAgain() {
        tv.openSpotlight()
        tv.press(Key.DirectionDown, times = 4)
        tv.press(Key.DirectionRight, times = 6)
        val inOtherRows = listOf(2, 4).flatMap { row -> (0..4).map { tv.built(inRow(row, it)) } }
        val inThisRow = (3..8).map { tv.built(inRow(3, it)) }
        assertTrue((inOtherRows + inThisRow).none { it == null })

        tv.press(Key.DirectionRight)
        assertEquals(inThisRow, (3..8).map { tv.built(inRow(3, it)) })

        tv.press(Key.DirectionDown)
        assertEquals(inOtherRows, listOf(2, 4).flatMap { row -> (0..4).map { tv.built(inRow(row, it)) } })
        tv.press(Key.DirectionUp)
        assertEquals(inThisRow, (3..8).map { tv.built(inRow(3, it)) })
    }

    @Test
    fun aPressBuildsNothingOfTheRowsThatCannotBeSeenYet() {
        tv.openSpotlight()
        tv.press(Key.DirectionDown, times = 3)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        fun rows() = (1..5).map(::drawn)
        var before = rows()

        tv.press(Key.DirectionDown)
        repeat(12) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals("frame $it", before, rows())
        }
        repeat(40) {
            compose.mainClock.advanceTimeByFrame()
            val now = rows()
            assertTrue("$before, then $now", now.zip(before).sumOf { (a, b) -> abs(a - b) } <= 1)
            before = now
        }
        assertEquals(listOf(6, 6, 6, 6, 6), rows())
    }
}
