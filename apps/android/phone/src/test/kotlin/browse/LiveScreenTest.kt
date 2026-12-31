package io.github.kemurixd.lurk.android.phone.browse

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.github.kemurixd.lurk.android.common.ui.Press
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.phone.PhoneFrame
import io.github.kemurixd.lurk.android.phone.channel
import io.github.kemurixd.lurk.android.phone.live
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.TopLiveIntent
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class LiveScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(live())
    private val intents = mutableListOf<TopLiveIntent>()
    private val opened = mutableListOf<Stream>()

    private fun show(first: TopLiveUiState = live()) {
        state = first
        compose.setContent {
            LurkTheme {
                PhoneFrame(state, onIntent = ::answer, onOpenStream = { opened += it })
            }
        }
    }

    /** Stands in for the core, as far as the screen can see. */
    private fun answer(intent: TopLiveIntent) {
        intents += intent
        if (intent is TopLiveIntent.SelectFilter) state = state.copy(filter = intent.filter)
        if (intent == TopLiveIntent.Refresh) state = state.copy(refreshing = true)
    }

    private fun row(index: Int) = hasContentDescription("${channel(index).displayName},", substring = true)

    private fun scrollTo(index: Int) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(row(index))

    @Test
    fun aTapOpensThatStreamOnceAndTwiceQuicklyStillOnce() {
        show()

        compose.onNode(row(1)).performClick().performClick()

        assertEquals(listOf(channel(1)), opened)
    }

    /** Rows are 74 high and stand 100 apart. What is between them belongs to the one above. */
    @Test
    fun aTapBetweenTwoRowsOpensTheOneAbove() {
        show()
        val above = compose.onNode(row(2)).getUnclippedBoundsInRoot()
        listOf(1.dp, 13.dp, 25.dp).forEach { under ->
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
            compose.onRoot().performTouchInput { click(Offset(above.middle.toPx(), (above.bottom + under).toPx())) }
        }

        assertEquals(List(3) { channel(2) }, opened)
        assertEquals("a screen reader's frame", 74f, above.height.value, 0.5f)
    }

    @Test
    fun aRowGivesWayUnderAFingerBelowItToo() {
        showStill()
        val before = compose.onNode(row(2)).getUnclippedBoundsInRoot()
        val width = compose.onNode(row(2)).widthInRoot()

        compose.onRoot().performTouchInput {
            down(Offset(before.middle.toPx(), (before.bottom + 13.dp).toPx()))
        }
        compose.mainClock.advanceTimeBy(300)

        assertEquals(Press.CARD, compose.onNode(row(2)).widthInRoot() / width, 0.002f)
    }

    private val DpRect.middle get() = (left + right) / 2

    private fun SemanticsNodeInteraction.widthInRoot() = fetchSemanticsNode().boundsInRoot.width

    @Test
    fun pullingDownRefreshes() {
        show()

        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeDown(startY = centerY, endY = bottom) }
        compose.mainClock.advanceTimeBy(600)

        assertTrue(intents.toString(), TopLiveIntent.Refresh in intents)
    }

    /** A screen reader scrolls by whole pages without a finger on the screen, so nobody would let go of the pull. */
    @Test
    fun aScreenReaderAtTheTopPullsNothing() {
        show()
        scrollTo(3)

        compose.onNode(hasScrollToNodeAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -3_000f) }
        compose.waitForIdle()

        compose.onNode(row(0)).assertIsDisplayed()
        compose.onNodeWithTag(PULL_CIRCLE).assertDoesNotExist()
        assertFalse(TopLiveIntent.Refresh in intents)
    }

    @Test
    fun theFilterOpensTheSheetAndTheChoiceChangesTheButton() {
        show()

        compose.onNodeWithText("All").performClick()
        compose.onNodeWithText("Show channels from").assertIsDisplayed()
        compose.onNodeWithText("Kick").performClick()
        compose.waitForIdle()

        assertTrue(TopLiveIntent.SelectFilter(PlatformFilter.KICK) in intents)
        compose.onNodeWithText("Show channels from").assertDoesNotExist()
        compose.onNodeWithText("Kick").assertIsDisplayed()
        compose.onNodeWithText("All").assertDoesNotExist()
    }

    @Test
    fun comingBackKeepsTheScrollPlace() {
        show()
        scrollTo(12)

        compose.onNodeWithText("Following").performClick()
        compose.onNodeWithText("Your channels, in one place").assertIsDisplayed()
        compose.onNodeWithText("Browse").performClick()

        compose.onNode(row(12)).assertIsDisplayed()
        compose.onNode(row(0)).assertDoesNotExist()
    }

    @Test
    fun theNameGoesUpWithTheListAndTheTabsStay() {
        show()
        val name = header()
        val tabs = compose.onNodeWithText("Live channels").getUnclippedBoundsInRoot().top
        val row = compose.onNode(row(3)).getUnclippedBoundsInRoot().top

        compose.onNode(hasScrollToNodeAction()).performTouchInput {
            down(center)
            moveBy(Offset(0f, -viewConfiguration.touchSlop))
            moveBy(Offset(0f, -30.dp.toPx()))
        }
        assertEquals(30f, (row - compose.onNode(row(3)).getUnclippedBoundsInRoot().top).value, 0.6f)
        assertEquals(30f, (name.top - header().top).value, 0.6f)
        assertEquals(30f, (tabs - compose.onNodeWithText("Live channels").getUnclippedBoundsInRoot().top).value, 0.6f)

        compose.onNode(hasScrollToNodeAction()).performTouchInput { moveBy(Offset(0f, -300.dp.toPx())) }
        val stays = tabs - name.height
        val now = compose.onNodeWithText("Live channels").getUnclippedBoundsInRoot().top
        assertTrue("$now, name ${name.height}", now >= 0.dp && now <= stays)
    }

    @Test
    fun aFingerThatStartsOnTheTabsMovesTheListToo() {
        show()
        val row = compose.onNode(row(3)).getUnclippedBoundsInRoot().top

        compose.onNodeWithText("Live channels").performTouchInput {
            down(center)
            moveBy(Offset(0f, -viewConfiguration.touchSlop))
            moveBy(Offset(0f, -40.dp.toPx()))
        }

        assertEquals(40f, (row - compose.onNode(row(3)).getUnclippedBoundsInRoot().top).value, 0.6f)
    }

    @Test
    fun nearTheEndItLoadsMore() {
        show()
        compose.waitForIdle()
        assertFalse(TopLiveIntent.LoadMore in intents)

        scrollTo(18)
        compose.waitForIdle()

        assertEquals(1, intents.count { it == TopLiveIntent.LoadMore })
    }

    @Test
    fun aListThatHasNoMoreAsksForNone() {
        show(live(canLoadMore = false))

        scrollTo(19)
        compose.waitForIdle()

        assertFalse(TopLiveIntent.LoadMore in intents)
    }

    @Test
    fun whenOneServiceFailsItSaysSoAndCanBeAskedAgain() {
        show(live(page = LivePage.Channels(notResponding = Platform.KICK)))

        compose.onNodeWithText("Kick isn't responding").assertIsDisplayed()
        compose.onNodeWithText("Retry").performClick()

        assertTrue(TopLiveIntent.Retry(Platform.KICK) in intents)
    }

    @Test
    fun aQuietServiceOffersTheOtherOne() {
        show(live(0, PlatformFilter.KICK, LivePage.Quiet(on = Platform.KICK, instead = Platform.TWITCH)))

        compose.onNodeWithText("It's quiet on Kick right now").assertIsDisplayed()
        compose.onNodeWithText("Plenty of people are live on Twitch, though.").assertIsDisplayed()
        compose.onNodeWithText("Watch Twitch instead").performClick()

        assertTrue(TopLiveIntent.SelectFilter(PlatformFilter.TWITCH) in intents)
    }

    @Test
    fun whenNobodyIsLiveAnywhereItCanBeAskedAgain() {
        show(live(0, page = LivePage.Quiet(on = null, instead = null)))

        compose.onNodeWithText("It's quiet right now").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()

        assertTrue(TopLiveIntent.Refresh in intents)
    }

    @Test
    fun offlineThereIsNothingToFilter() {
        show(live(0, page = LivePage.Offline))

        compose.onNodeWithText("You're offline").assertIsDisplayed()
        compose.onNodeWithText("Lurk will load this page as soon as you have a connection.").assertIsDisplayed()
        compose.onNodeWithText("All").assertDoesNotExist()
        compose.onNodeWithText("Try again").performClick()

        assertTrue(TopLiveIntent.Refresh in intents)
    }

    @Test
    fun whenBothServicesAreDownThePageNamesBoth() {
        show(live(0, page = LivePage.NotResponding(platform = null)))

        compose.onNodeWithText("Twitch and Kick aren't responding").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()

        assertTrue(TopLiveIntent.Refresh in intents)
    }

    @Test
    fun whenTheOneServiceShownIsDownTheFilterStaysInReach() {
        show(live(0, PlatformFilter.KICK, LivePage.NotResponding(platform = Platform.KICK)))

        compose.onNodeWithText("Kick isn't responding").assertIsDisplayed()
        compose.onNodeWithText("Kick").assertIsDisplayed()
    }

    @Test
    fun categoriesAndSearchCannotBeOpenedYet() {
        show()

        compose.onNodeWithText("Categories").assertIsNotEnabled()
        compose.onNodeWithText("Search").assertIsNotEnabled()
        compose.onNode(hasText("Categories")).performClick()
        compose.onNodeWithContentDescription("Account").assertIsNotEnabled()
        compose.onNode(row(0)).assertIsDisplayed()
    }

    @Test
    fun thePagesCrossOver() {
        show()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        compose.onNodeWithText("Following").performClick()
        compose.mainClock.advanceTimeBy(96)
        compose.onNodeWithText("Your channels, in one place").assertExists()
        compose.onNode(row(0)).assertExists()
        // What is on its way out opens nothing any more.
        compose.onNode(row(0)).performClick()
        assertEquals(emptyList<Stream>(), opened)

        compose.mainClock.advanceTimeBy(150 - 96 + 48)
        compose.onNode(row(0)).assertDoesNotExist()
        compose.onNodeWithText("Your channels, in one place").assertIsDisplayed()
    }

    @Test
    fun aRowGivesWayUnderAFinger() {
        show()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val width =
            compose
                .onNode(row(1))
                .fetchSemanticsNode()
                .boundsInRoot.width

        compose.onNode(row(1)).performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(300)

        assertEquals(
            Press.CARD,
            compose
                .onNode(row(1))
                .fetchSemanticsNode()
                .boundsInRoot.width / width,
            0.002f,
        )
    }

    private fun header() = compose.onNode(isHeading() and hasText("Browse")).getUnclippedBoundsInRoot()

    private fun circle() = compose.onNodeWithTag(PULL_CIRCLE)

    /** A spinner never comes to rest, so from here the test moves the clock. */
    private fun showStill(first: TopLiveUiState = live()) {
        show(first)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    private fun pull(
        by: Dp = 300.dp,
        millis: Long = 400,
    ) {
        compose.onNode(hasScrollToNodeAction()).performTouchInput {
            swipeDown(startY = 300f, endY = 300f + by.toPx(), durationMillis = millis)
        }
        settle()
    }

    private fun refreshes() = intents.count { it == TopLiveIntent.Refresh }

    @Test
    fun pullingMovesThePageNameDownToo() {
        showStill()
        val before = header().top
        val tabs = compose.onNodeWithText("Live channels").getUnclippedBoundsInRoot().top
        val row = compose.onNode(row(0)).getUnclippedBoundsInRoot().top

        pull()

        assertEquals(1, refreshes())
        assertEquals(44f, (header().top - before).value, 0.6f)
        assertEquals(44f, (compose.onNodeWithText("Live channels").getUnclippedBoundsInRoot().top - tabs).value, 0.6f)
        assertEquals(44f, (compose.onNode(row(0)).getUnclippedBoundsInRoot().top - row).value, 0.6f)

        compose.runOnUiThread { state = state.copy(refreshing = false) }
        settle()
        assertEquals(before, header().top)
        circle().assertDoesNotExist()
    }

    @Test
    fun theCircleIsAboveThePageName() {
        showStill()
        val top = compose.onNode(hasScrollToNodeAction()).getUnclippedBoundsInRoot().top

        pull()

        val circle = circle().getUnclippedBoundsInRoot()
        assertEquals(28f, circle.height.value, 0.6f)
        assertEquals(28f, circle.width.value, 0.6f)
        assertEquals(top.value + 8f, circle.top.value, 0.6f)
        assertEquals(412f / 2, (circle.left + circle.right).value / 2, 0.6f)
        assertTrue("$circle, name at ${header().top}", circle.bottom < header().top)
    }

    @Test
    fun aShortPullGoesBackAndLoadsNothing() {
        showStill()
        val before = header().top
        compose.onNode(hasScrollToNodeAction()).performTouchInput {
            down(Offset(centerX, 300f))
            repeat(8) { moveBy(Offset(0f, 10.dp.toPx())) }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        assertTrue("it follows the finger", header().top > before)

        compose.onNode(hasScrollToNodeAction()).performTouchInput { up() }
        settle()

        assertEquals(before, header().top)
        assertEquals(0, refreshes())
    }

    @Test
    fun asksOnce() {
        showStill()
        pull()
        pull()
        assertEquals(1, refreshes())
    }

    @Test
    fun aPullWhileItRefreshesByItselfOnlyShowsTheCircle() {
        showStill(live(refreshing = true))
        pull()
        assertEquals(0, refreshes())
        circle().assertExists()

        compose.runOnUiThread { state = state.copy(refreshing = false) }
        settle()
        circle().assertDoesNotExist()
    }

    @Test
    fun aRefreshByItselfShowsNoCircle() {
        showStill()
        val before = header().top
        compose.runOnUiThread { state = state.copy(refreshing = true) }
        settle()
        assertEquals(before, header().top)
        circle().assertDoesNotExist()
    }

    @Test
    fun pullingFromFurtherDownScrollsFirst() {
        showStill()
        compose.mainClock.autoAdvance = true
        scrollTo(14)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        val before = compose.onNode(row(14)).getUnclippedBoundsInRoot().top

        // Slowly, so that it doesn't go on by itself afterwards.
        pull(by = 200.dp, millis = 3000)

        assertEquals(0, refreshes())
        val moved = compose.onNode(row(14)).getUnclippedBoundsInRoot().top - before
        assertTrue("$moved", moved > 150.dp)
        circle().assertDoesNotExist()
    }

    @Test
    fun followingHasNothingToLoadYet() {
        showStill()
        compose.onNodeWithText("Following").performClick()
        settle()
        val name = compose.onNode(isHeading() and hasText("Following"))
        val before = name.getUnclippedBoundsInRoot().top
        compose.onNodeWithText("Your channels, in one place").performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, 10.dp.toPx())) }
        }
        settle()
        assertEquals(before, name.getUnclippedBoundsInRoot().top)
        circle().assertDoesNotExist()
        assertEquals(0, refreshes())
    }
}
