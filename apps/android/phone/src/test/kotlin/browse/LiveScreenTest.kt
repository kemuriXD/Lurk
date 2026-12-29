package io.github.kemurixd.lurk.android.phone.browse

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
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
    }

    private fun row(index: Int) = hasContentDescription("${channel(index).displayName},", substring = true)

    private fun scrollTo(index: Int) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(row(index))

    @Test
    fun aTapOpensThatStreamOnceAndTwiceQuicklyStillOnce() {
        show()

        compose.onNode(row(1)).performClick().performClick()

        assertEquals(listOf(channel(1)), opened)
    }

    @Test
    fun pullingDownRefreshes() {
        show()

        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeDown(startY = centerY, endY = bottom) }
        compose.waitForIdle()

        assertTrue(intents.toString(), TopLiveIntent.Refresh in intents)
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
}
