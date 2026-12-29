package io.github.kemurixd.lurk.android.tv

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.TopLiveIntent
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.common.TvBackStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

/** What the TV decides about the focus, Back and the time away, without a screen. */
class TvModelTest {
    private val asked = mutableListOf<TopLiveIntent>()
    private var now = 1_000L
    private val model = TvModel(noList(LivePage.Loading), asked::add, noSpotlight(), now = { now })

    private fun opened() {
        model.openingEnded()
        model.show(live())
    }

    private fun move(vararg ways: TvMove) = ways.forEach(model::move)

    private fun down(times: Int) = repeat(times) { model.move(TvMove.DOWN) }

    private val filter = TvSpot.Filter(PlatformFilter.KICK)
    private val browse = TvSpot.Menu(TvPlace.BROWSE)
    private val following = TvSpot.Menu(TvPlace.FOLLOWING)

    @Test
    fun theLoadingPageHoldsTheFocusAndThenTheFirstChannelGetsIt() {
        assertEquals(TvSpot.Loading, model.focused)
        opened()
        assertEquals(card(0), model.focused)
        assertEquals(TvPlace.BROWSE, model.place)
    }

    @Test
    fun aRefreshOfEveryNumberMovesNothing() {
        opened()
        down(5)

        model.show(live(streams = List(40) { channel(it).copy(viewers = 7, title = "New") }))

        assertEquals(card(15), model.focused)
        assertEquals(5, model.grid.top)
        assertEquals(7L, model.live.streams[15].viewers)
    }

    @Test
    fun whenTheFocusedChannelHasGoneTheOneInItsPlaceGetsTheFocus() {
        opened()
        down(2)

        model.show(live(streams = List(40, ::channel) - channel(6)))

        assertEquals(card(7), model.focused)
    }

    @Test
    fun nearTheEndItAsksForMoreAndAFailedPageAgain() {
        opened()
        down(9)
        assertEquals(emptyList<TopLiveIntent>(), asked)
        down(1)
        assertEquals(listOf(TopLiveIntent.LoadMore), asked)

        model.show(live().copy(loadMoreErrors = mapOf(Platform.KICK to LurkError.Offline)))
        assertEquals(Platform.KICK, model.notResponding)
        move(TvMove.RIGHT)
        assertEquals(listOf(TopLiveIntent.LoadMore, TopLiveIntent.Retry(Platform.KICK)), asked)
    }

    @Test
    fun withNoMoreToLoadOrWhileItLoadsNothingIsAskedFor() {
        opened()
        model.show(live(canLoadMore = false))
        down(12)
        model.show(live().copy(loadingMore = true))
        down(1)
        assertEquals(emptyList<TopLiveIntent>(), asked)
    }

    @Test
    fun theHeaderIsAboveTheFirstRowAndLeadsBackToTheSameCard() {
        opened()
        move(TvMove.UP)
        assertEquals(TvSpot.LiveChannels, model.focused)
        move(TvMove.DOWN)
        assertEquals(card(0), model.focused)

        move(TvMove.RIGHT, TvMove.RIGHT, TvMove.UP)
        assertEquals(TvSpot.Filter(PlatformFilter.ALL), model.focused)
        move(TvMove.DOWN)
        assertEquals(card(2), model.focused)
    }

    @Test
    fun upFromTheMiddleIsLiveChannels() {
        opened()
        move(TvMove.RIGHT, TvMove.UP)
        assertEquals(TvSpot.LiveChannels, model.focused)
        move(TvMove.DOWN)
        assertEquals(card(1), model.focused)
    }

    @Test
    fun upFromTheRightIsTheFilter() {
        opened()
        move(TvMove.RIGHT, TvMove.RIGHT, TvMove.UP)
        assertEquals(TvSpot.Filter(PlatformFilter.ALL), model.focused)
        // From a filter it goes to the right, and from the page tab to the middle.
        move(TvMove.LEFT, TvMove.DOWN)
        assertEquals(card(1), model.focused)
        move(TvMove.UP, TvMove.RIGHT, TvMove.DOWN)
        assertEquals(card(2), model.focused)
    }

    @Test
    fun theLastRowWithOneCardTakesTheFocus() {
        model.openingEnded()
        model.show(live(count = 37, canLoadMore = false))
        move(TvMove.RIGHT, TvMove.RIGHT)
        down(12)
        assertEquals(card(36), model.focused)
        move(TvMove.UP)
        assertEquals(card(35), model.focused)
    }

    private val oneDown = live(page = LivePage.Channels(notResponding = Platform.KICK))

    @Test
    fun upFromTheFirstRowIsTryAgain() {
        opened()
        model.show(oneDown)
        move(TvMove.RIGHT, TvMove.RIGHT, TvMove.UP)
        assertEquals(TvSpot.TryAgain, model.focused)
        move(TvMove.RIGHT)
        assertEquals(TvSpot.TryAgain, model.focused)
        move(TvMove.DOWN)
        assertEquals(card(2), model.focused)

        down(1)
        move(TvMove.UP)
        assertEquals(card(2), model.focused)
        move(TvMove.UP, TvMove.LEFT)
        assertEquals(browse, model.focused)
        move(TvMove.RIGHT)
        assertEquals(TvSpot.TryAgain, model.focused)
    }

    @Test
    fun upAgainIsTheHeader() {
        opened()
        model.show(oneDown)
        move(TvMove.UP, TvMove.UP)
        assertEquals(TvSpot.LiveChannels, model.focused)
        move(TvMove.DOWN)
        assertEquals(TvSpot.TryAgain, model.focused)
    }

    @Test
    fun aMessageNeverTakesTheFocus() {
        opened()
        down(3)
        model.show(oneDown)
        assertEquals(card(9), model.focused)
        model.show(live())
        assertEquals(card(9), model.focused)

        // Not even when it comes back after it went from under the focus while the menu was open.
        repeat(3) { move(TvMove.UP) }
        model.show(oneDown)
        move(TvMove.UP, TvMove.LEFT)
        model.show(live())
        model.show(oneDown)
        move(TvMove.RIGHT)
        assertEquals(card(0), model.focused)
    }

    @Test
    fun whenItGoesTheFocusIsOnTheFirstCard() {
        opened()
        move(TvMove.RIGHT)
        model.show(oneDown)
        move(TvMove.UP)
        model.show(live())
        assertEquals(card(0), model.focused)
        assertNull(model.notResponding)
        move(TvMove.UP)
        assertEquals(TvSpot.LiveChannels, model.focused)
    }

    @Test
    fun pressingTwiceAsksOnce() {
        opened()
        model.show(oneDown)
        move(TvMove.UP)
        model.press()
        model.show(oneDown.copy(retrying = setOf(Platform.KICK)))
        model.press()
        assertEquals(listOf<TopLiveIntent>(TopLiveIntent.Retry(Platform.KICK)), asked)
    }

    @Test
    fun failingAgainKeepsTheFocusOnIt() {
        opened()
        model.show(oneDown)
        move(TvMove.UP)
        model.press()
        model.show(oneDown.copy(retrying = setOf(Platform.KICK)))
        model.show(oneDown)
        assertEquals(TvSpot.TryAgain, model.focused)
        model.press()
        assertEquals(List<TopLiveIntent>(2) { TopLiveIntent.Retry(Platform.KICK) }, asked)
    }

    @Test
    fun withoutAMessageThereIsNothingToTryAgain() {
        opened()
        model.focus(TvSpot.TryAgain)
        assertEquals(card(0), model.focused)
        model.press(TvSpot.TryAgain)
        assertEquals(emptyList<TopLiveIntent>(), asked)
    }

    @Test
    fun belowTheHeaderIsTheCardUnderIt() {
        opened()
        move(TvMove.UP, TvMove.RIGHT, TvMove.RIGHT, TvMove.RIGHT, TvMove.RIGHT)
        assertEquals(filter, model.focused)
        move(TvMove.DOWN)
        assertEquals(card(2), model.focused)

        // Up goes to the chosen filter, which is "All".
        move(TvMove.UP, TvMove.LEFT)
        assertEquals(TvSpot.LiveChannels, model.focused)
        move(TvMove.DOWN)
        assertEquals(card(1), model.focused)
    }

    @Test
    fun theMenuOpensOnTheCurrentPlaceAndSkipsWhatIsNotReady() {
        opened()
        down(6)
        move(TvMove.LEFT)
        assertEquals(browse, model.focused)
        assertTrue(model.isMenuOpen)

        move(TvMove.DOWN, TvMove.LEFT)
        assertEquals(browse, model.focused)
        move(TvMove.UP)
        assertEquals(following, model.focused)
        move(TvMove.UP, TvMove.UP)
        assertEquals(TvSpot.Menu(TvPlace.SPOTLIGHT), model.focused)
        assertEquals(TvPlace.BROWSE, model.place)

        move(TvMove.RIGHT)
        assertEquals(card(18), model.focused)
        assertEquals(6, model.grid.top)
    }

    @Test
    fun aPressInTheMenuMovesTheFocusIntoThePage() {
        opened()
        down(3)
        move(TvMove.LEFT, TvMove.UP)
        model.press()
        assertEquals(TvPlace.FOLLOWING, model.place)
        assertEquals(TvSpot.BrowseLive, model.focused)
        assertEquals(TvPlace.FOLLOWING, model.followed)

        move(TvMove.UP, TvMove.DOWN, TvMove.RIGHT)
        assertEquals(TvSpot.BrowseLive, model.focused)
        move(TvMove.LEFT)
        assertEquals(following, model.focused)
        move(TvMove.RIGHT)
        model.press()
        assertEquals(TvPlace.BROWSE, model.place)
        assertEquals(card(9), model.focused)
        assertEquals(TvPlace.BROWSE, model.followed)
    }

    @Test
    fun whatIsNotReadyCannotGetTheFocusOrBePressed() {
        opened()
        model.focus(TvSpot.Menu(TvPlace.SETTINGS))
        model.press(TvSpot.Menu(TvPlace.SEARCH))
        assertEquals(card(0), model.focused)
        assertEquals(TvPlace.BROWSE, model.place)
    }

    @Test
    fun aCardThatHasGoneCannotGetTheFocus() {
        opened()
        model.focus(card(99))
        assertEquals(card(0), model.focused)
        model.focus(card(22))
        assertEquals(card(22), model.focused)
        assertEquals(7, model.grid.top)
    }

    @Test
    fun whileTheMenuIsOpenAFreshListDoesNotTakeTheFocus() {
        opened()
        down(2)
        move(TvMove.LEFT)
        model.show(live(streams = List(40, ::channel) - channel(6)))
        assertEquals(browse, model.focused)
        move(TvMove.RIGHT)
        assertEquals(card(7), model.focused)
    }

    @Test
    fun anotherFilterStartsAtTheTopAndKeepsTheFocus() {
        opened()
        model.focus(filter)
        model.press()
        assertEquals(listOf(TopLiveIntent.SelectFilter(PlatformFilter.KICK)), asked)

        model.show(noList(LivePage.Loading, PlatformFilter.KICK))
        assertEquals(filter, model.focused)
        model.show(live(filter = PlatformFilter.KICK))
        assertEquals(filter, model.focused)
        move(TvMove.DOWN)
        assertEquals(card(2), model.focused)
    }

    @Test
    fun aListWithAnotherFilterIsNotScrolledToWhereItsLastFirstChannelIs() {
        opened()
        model.focus(TvSpot.Filter(PlatformFilter.ALL))
        model.show(live(filter = PlatformFilter.KICK, streams = List(20) { channel(30 + it) }))
        model.press()
        model.show(live(count = 60))
        assertEquals(TvSpot.Filter(PlatformFilter.ALL), model.focused)
        assertEquals(0, model.grid.top)
        move(TvMove.DOWN)
        assertEquals(card(2), model.focused)
    }

    @Test
    fun messagesHaveOneAnswer() {
        model.openingEnded()
        model.show(noList(LivePage.Offline))
        assertEquals(TvSpot.Answer, model.focused)
        model.press()
        model.show(noList(LivePage.NotResponding(null)))
        model.press()
        model.show(noList(LivePage.Quiet(on = null, instead = null)))
        model.press()
        model.show(noList(LivePage.Quiet(Platform.KICK, Platform.TWITCH), PlatformFilter.KICK))
        model.press()
        val again = TopLiveIntent.Refresh
        assertEquals(listOf(again, again, again, TopLiveIntent.SelectFilter(PlatformFilter.TWITCH)), asked)

        model.show(live(filter = PlatformFilter.TWITCH))
        assertEquals(card(0), model.focused)
    }

    @Test
    fun aMessageLiesBetweenTheHeaderAndTheMenu() {
        model.openingEnded()
        model.show(noList(LivePage.Offline))
        move(TvMove.UP)
        assertEquals(TvSpot.LiveChannels, model.focused)
        move(TvMove.DOWN)
        assertEquals(TvSpot.Answer, model.focused)
        move(TvMove.LEFT)
        assertEquals(browse, model.focused)
        move(TvMove.RIGHT)
        assertEquals(TvSpot.Answer, model.focused)
    }

    @Test
    fun backGoesToTheFirstRowThenTheMenuThenOut() {
        opened()
        down(5)
        move(TvMove.RIGHT, TvMove.RIGHT)
        assertEquals(TvBackStep.FIRST_ROW, model.back)
        model.goBack()
        assertEquals(card(2), model.focused)
        assertEquals(0, model.grid.top)
        assertEquals(TvBackStep.TO_RAIL, model.back)
        model.goBack()
        assertEquals(browse, model.focused)
        assertEquals(TvBackStep.EXIT, model.back)
        model.goBack()
        assertEquals(browse, model.focused)
    }

    @Test
    fun inTheMenuBackLeavesWhateverRowThePageIsOn() {
        opened()
        down(5)
        move(TvMove.LEFT)
        assertEquals(TvBackStep.EXIT, model.back)
    }

    @Test
    fun aPageWithoutRowsGoesStraightToTheMenu() {
        opened()
        down(5)
        move(TvMove.LEFT, TvMove.UP)
        model.press()
        assertEquals(TvBackStep.TO_RAIL, model.back)
        model.goBack()
        assertEquals(following, model.focused)
    }

    @Test
    fun aPressOpensAStreamAndClosingItReturnsToItsCard() {
        opened()
        down(5)
        // Nothing opens streams yet.
        model.press()
        assertFalse(model.isWatching)

        val watched = mutableListOf<Stream>()
        model.onWatch = watched::add
        model.press()
        model.press()
        assertEquals(listOf(channel(15)), watched)
        assertTrue(model.isWatching)
        assertNull(model.followed)
        move(TvMove.DOWN)
        model.focus(card(0))

        model.streamClosed()
        assertFalse(model.isWatching)
        assertEquals(TvPlace.BROWSE, model.followed)
        assertEquals(card(15), model.focused)
        model.show(live(streams = List(40, ::channel) - channel(15)))
        assertEquals(card(16), model.focused)
    }

    @Test
    fun aKeyThatWentDownBeforeAStreamCountsForNothingAfterIt() {
        opened()
        model.onWatch = {}
        model.pressed = card(0)
        model.press()
        model.streamClosed()
        assertNull(model.pressed)
    }

    @Test
    fun aCardPressedWithoutTheRemoteGetsTheFocusToo() {
        opened()
        model.onWatch = {}
        model.press(card(9))
        model.streamClosed()
        assertEquals(card(9), model.focused)
    }

    @Test
    fun duringTheOpeningAPressOnACardOpensNothing() {
        model.onWatch = {}
        model.show(live())
        model.press()
        assertFalse(model.isWatching)
        model.openingEnded()
        model.press()
        assertTrue(model.isWatching)
    }

    private fun awayFor(minutes: Int) {
        model.wentAway()
        assertNull(model.followed)
        now += minutes.minutes.inWholeMilliseconds
        model.cameBack()
    }

    @Test
    fun aMinuteBeforeHalfAnHourItIsWhereItWasLeft() {
        opened()
        down(5)
        move(TvMove.LEFT, TvMove.UP)
        model.press()
        awayFor(29)
        assertEquals(TvPlace.FOLLOWING, model.place)
        assertEquals(TvSpot.BrowseLive, model.focused)
        assertEquals(5, model.grid.top)
    }

    @Test
    fun afterHalfAnHourItStartsAfresh() {
        opened()
        down(5)
        move(TvMove.LEFT, TvMove.UP)
        model.press()
        awayFor(30)
        assertEquals(TvPlace.BROWSE, model.place)
        assertEquals(card(0), model.focused)
        assertEquals(0, model.grid.top)
        assertEquals(TvPlace.BROWSE, model.followed)
    }

    @Test
    fun startedAfreshItIsOnWhicheverChannelIsFirstThen() {
        opened()
        down(5)
        awayFor(30)
        model.show(live(streams = List(40, ::channel).reversed()))
        assertEquals(card(39), model.focused)
        assertEquals(0, model.grid.top)
    }

    @Test
    fun aStreamThatStoppedIsClosedAfterHalfAnHourAndOneThatPlaysIsNot() {
        opened()
        down(5)
        model.onWatch = {}
        model.onLeaveStream = model::streamClosed
        model.press()
        model.isPlaying = { true }
        awayFor(60)
        assertTrue(model.isWatching)
        model.isPlaying = { false }
        awayFor(60)
        assertFalse(model.isWatching)
        assertEquals(card(0), model.focused)
    }

    @Test
    fun aRowThatIsNotFullYetWaitsForTheNextPage() {
        model.openingEnded()
        model.show(live(count = 38))
        repeat(2) { move(TvMove.RIGHT) }
        down(20)
        assertEquals(card(35), model.focused)

        model.show(live(count = 60))
        down(1)
        assertEquals(card(38), model.focused)
    }

    @Test
    fun atTheEndOfEverythingTheLastRowShowsHoweverShortItIs() {
        model.openingEnded()
        model.show(live(count = 38, canLoadMore = false))
        down(20)
        assertEquals(card(36), model.focused)
        model.show(live(count = 3))
        assertEquals(card(2), model.focused)
    }
}
