package io.github.kemurixd.lurk.android.tv

import android.app.Application
import android.view.KeyEvent
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.TopLiveIntent
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent

/** Something always has the focus, and only the viewer moves it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvFocusTest {
    @get:Rule
    val compose = createComposeRule()

    private val tv = TvScreen(compose)
    private val browse = TvSpot.Menu(TvPlace.BROWSE)
    private val following = TvSpot.Menu(TvPlace.FOLLOWING)

    private fun openFollowing() {
        tv.press(Key.DirectionLeft)
        tv.press(Key.DirectionUp)
        tv.press(Key.DirectionCenter)
    }

    @Test
    fun everyPageHasSomethingFocused() {
        tv.open(noList(LivePage.Loading))
        tv.assertFocused(TvSpot.Loading)
        listOf(
            LivePage.Offline,
            LivePage.NotResponding(null),
            LivePage.NotResponding(Platform.KICK),
            LivePage.Quiet(null, null),
            LivePage.Quiet(Platform.KICK, Platform.TWITCH),
        ).forEach {
            tv.show(noList(it))
            tv.assertFocused(TvSpot.Answer)
        }
        tv.show(live())
        tv.assertFocused(card(0))
        openFollowing()
        tv.assertFocused(TvSpot.BrowseLive)
    }

    @Test
    fun offlineAndThenBackTheFirstChannelGetsTheFocus() {
        tv.open(noList(LivePage.Offline))
        tv.press(Key.DirectionCenter)
        assertEquals(listOf(TopLiveIntent.Refresh), tv.asked)
        tv.show(noList(LivePage.Loading))
        tv.assertFocused(TvSpot.Loading)
        tv.show(live())
        tv.assertFocused(card(0))
    }

    @Test
    fun aQuietServiceOffersTheOther() {
        tv.open(noList(LivePage.Quiet(Platform.KICK, Platform.TWITCH), PlatformFilter.KICK))
        compose.onNodeWithText("Watch Twitch instead").assertExists()
        tv.press(Key.Enter)
        assertEquals(listOf(TopLiveIntent.SelectFilter(PlatformFilter.TWITCH)), tv.asked)
    }

    @Test
    fun theMenuOpensOnTheCurrentPlaceAndGoesPastWhatIsNotReady() {
        tv.open()
        tv.press(Key.DirectionDown, times = 6)
        tv.press(Key.DirectionLeft)
        tv.assertFocused(browse)
        compose.onNodeWithTag(browse.tag).assertIsSelected()
        listOf(TvPlace.SEARCH, TvPlace.SETTINGS).forEach {
            compose.onNodeWithTag(TvSpot.Menu(it).tag).assertIsNotEnabled()
        }

        tv.press(Key.DirectionDown, times = 3)
        tv.assertFocused(browse)
        tv.press(Key.DirectionUp)
        tv.assertFocused(following)
        tv.press(Key.DirectionUp, times = 3)
        tv.assertFocused(TvSpot.Menu(TvPlace.SPOTLIGHT))

        tv.press(Key.DirectionRight)
        tv.assertFocused(card(18))
        assertEquals(92f, tv.top(18), 0.5f)
    }

    @Test
    fun theClosedMenuCoversNothingOfThePage() {
        tv.open()
        TvPlace.entries.forEach { compose.onNodeWithTag(TvSpot.Menu(it).tag).assertWidthIsEqualTo(44.dp) }
        tv.press(Key.DirectionLeft)
        compose.onNodeWithTag(browse.tag).assertWidthIsEqualTo(252.dp)
    }

    /** The bare icons are 22 wide in a box of 44, so they stand 40 from the edge, which every TV shows. */
    @Test
    fun theMenuStandsCloseToTheEdgeAndThePageBesideIt() {
        fun assertPlaces() {
            TvPlace.entries.forEach { assertEquals(it.name, 29f, tv.left(TvSpot.Menu(it)), 0.5f) }
        }
        tv.open()
        assertPlaces()
        assertEquals(112f, tv.left(card(0)), 0.5f)
        tv.press(Key.DirectionLeft)
        assertPlaces()
        assertEquals(112f, tv.left(card(0)), 0.5f)

        tv.press(Key.DirectionUp, times = 2)
        tv.press(Key.DirectionCenter)
        tv.showSpotlight(spotlight())
        assertPlaces()
        assertEquals(112f, tv.left(TvSpot.Watch), 0.5f)
        assertEquals(112f, tv.left(inRow(0, 0)), 0.5f)
    }

    @Test
    fun followingLeadsToTheLiveChannels() {
        tv.open()
        tv.press(Key.DirectionDown, times = 2)
        openFollowing()
        compose.onNodeWithText("Your channels, in one place").assertExists()
        compose.onNodeWithText("Sign in with your phone").assertIsNotEnabled()
        tv.press(Key.DirectionCenter)
        tv.assertFocused(card(6))
    }

    @Test
    fun theFiltersKeepTheFocusWhileTheListChanges() {
        tv.open()
        tv.press(Key.DirectionUp)
        tv.press(Key.DirectionRight, times = 3)
        val kick = TvSpot.Filter(PlatformFilter.KICK)
        tv.assertFocused(kick)
        tv.press(Key.DirectionCenter)
        assertEquals(listOf(TopLiveIntent.SelectFilter(PlatformFilter.KICK)), tv.asked)
        tv.show(noList(LivePage.Loading, PlatformFilter.KICK))
        tv.assertFocused(kick)
        tv.show(live(filter = PlatformFilter.KICK))
        tv.assertFocused(kick)
        compose.onNodeWithTag(kick.tag).assertIsSelected()
    }

    private fun changed(index: Int): Stream =
        channel(index).copy(viewers = 7L * index, title = "New", category = null, thumbnailUrl = null)

    @Test
    fun aRefreshOfEveryNumberLeavesTheFocusWhereItIs() {
        tv.open()
        tv.press(Key.DirectionDown, times = 3)
        tv.press(Key.DirectionRight)
        tv.show(live(streams = List(40, ::changed)))
        tv.assertFocused(card(10))
        assertEquals(92f, tv.top(10), 0.5f)
        tv.press(Key.DirectionRight)
        tv.assertFocused(card(11))
    }

    @Test
    fun whenTheFocusedChannelEndsTheOneInItsPlaceGetsTheFocus() {
        tv.open()
        tv.press(Key.DirectionDown, times = 3)
        tv.show(live(streams = List(40, ::channel) - channel(9)))
        tv.assertFocused(card(10))
        // The key still works, though what had the focus is no longer drawn.
        tv.press(Key.DirectionDown)
        tv.assertFocused(card(13))
    }

    @Test
    fun aListThatShrinksToAFewIsFollowedToItsEnd() {
        tv.open(live(120))
        tv.press(Key.DirectionDown, times = 25)
        tv.show(live(3))
        tv.assertFocused(card(2))
        assertEquals(92f, tv.top(2), 0.5f)
        tv.press(Key.DirectionLeft)
        tv.assertFocused(card(1))
    }

    @Test
    fun refreshesDuringAHeldKeyTakeNothingAway() {
        tv.open(live(200))
        compose.onRoot().performKeyInput {
            keyDown(Key.DirectionDown)
            repeat(30) {
                advanceEventTime(130)
                tv.model.show(live(streams = List(200) { i -> channel(i).copy(viewers = it.toLong()) }))
            }
            keyUp(Key.DirectionDown)
        }
        compose.waitForIdle()
        val row = tv.model.grid.row
        assertTrue("only $row rows", row > 20)
        tv.assertFocused(card(row * 3))
        assertEquals(92f, tv.top(row * 3), 0.5f)
    }

    private fun TvKeys.arrow(
        repeat: Int = 0,
        code: Int = KeyEvent.KEYCODE_DPAD_DOWN,
    ) = on(ComposeKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, repeat)))

    @Test
    fun aHeldButtonMovesEvery120Milliseconds() {
        var now = 0L
        tv.model.openingEnded()
        tv.model.show(live(200))
        val keys = TvKeys(tv.model) { now }
        // How far apart the moves came.
        val moves = mutableListOf<Long>()
        repeat(31) {
            now = it * 40L
            val before = tv.model.grid.row
            assertTrue("the system never gets an arrow", keys.arrow(repeat = it))
            if (tv.model.grid.row > before) moves += now
        }
        assertTrue("$moves", moves.size in 10..11)
        assertTrue("$moves", moves.zipWithNext().all { (a, b) -> b - a >= 120 })
    }

    @Test
    fun quickSinglePressesAllCount() {
        var now = 0L
        tv.model.openingEnded()
        tv.model.show(live(200))
        val keys = TvKeys(tv.model) { now }
        repeat(10) {
            keys.arrow()
            now += 40
        }
        assertEquals(10, tv.model.grid.row)

        // Another button right after a held one doesn't wait either.
        keys.arrow(repeat = 1)
        now += 10
        keys.arrow(code = KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(1, tv.model.grid.index % 3)
    }

    @Test
    fun aHeldKeyIsOnePress() {
        tv.open()
        var opened = 0
        tv.model.onWatch = { opened++ }
        compose.onRoot().performKeyInput {
            keyDown(Key.DirectionCenter)
            advanceEventTime(1_500)
        }
        assertEquals(0, opened)
        compose.onRoot().performKeyInput { keyUp(Key.DirectionCenter) }
        assertEquals(1, opened)
    }

    @Test
    fun aPressThatBeganElsewhereDoesNotCount() {
        tv.open()
        var opened = 0
        tv.model.onWatch = { opened++ }
        compose.onRoot().performKeyInput {
            keyDown(Key.DirectionCenter)
            advanceEventTime(50)
            pressKey(Key.DirectionRight)
            keyUp(Key.DirectionCenter)
        }
        assertEquals(0, opened)
    }

    @Test
    fun aKeyStillArrivesAfterTheSystemTookTheFocusAway() {
        lateinit var system: FocusManager
        tv.model.openingEnded()
        tv.model.show(live())
        compose.setContent {
            system = LocalFocusManager.current
            LurkTheme { TvFrame(tv.model, now = NOW::toEpochMilliseconds) }
        }
        compose.runOnIdle { system.clearFocus(force = true) }
        tv.press(Key.DirectionDown)
        tv.assertFocused(card(3))
    }

    @Test
    fun aScreenReaderCanGiveTheFocusAndPress() {
        tv.open()
        compose.onNodeWithTag(card(6).tag).performSemanticsAction(SemanticsActions.RequestFocus)
        tv.assertFocused(card(6))
        compose.onNodeWithTag(browse.tag).performSemanticsAction(SemanticsActions.OnClick)
        tv.assertFocused(card(6))
        compose.onNodeWithTag(card(1).tag).assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf("PawnStorm, Kick, Chess, 21,001 viewers, Full run with no saves"),
            ),
        )
    }
}
