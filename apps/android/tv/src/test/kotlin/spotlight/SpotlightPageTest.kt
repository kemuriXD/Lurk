package io.github.kemurixd.lurk.android.tv.spotlight

import io.github.kemurixd.lurk.android.tv.SpotlightRows
import io.github.kemurixd.lurk.android.tv.TvModel
import io.github.kemurixd.lurk.android.tv.TvMove
import io.github.kemurixd.lurk.android.tv.TvPlace
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.channel
import io.github.kemurixd.lurk.android.tv.inRow
import io.github.kemurixd.lurk.android.tv.live
import io.github.kemurixd.lurk.android.tv.noSpotlight
import io.github.kemurixd.lurk.android.tv.row
import io.github.kemurixd.lurk.android.tv.spotlight
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.SpotlightIntent
import io.github.kemurixd.lurk.feature.browse.TopLiveIntent
import io.github.kemurixd.lurk.feature.common.TvBackStep
import io.github.kemurixd.lurk.feature.common.key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

/** What Spotlight decides about the focus and asks of the core, which has tests of its own for the big channel. */
class SpotlightPageTest {
    private val asked = mutableListOf<SpotlightIntent>()
    private val askedOfBrowse = mutableListOf<TopLiveIntent>()
    private var now = 1_000L
    private val model = TvModel(live(), askedOfBrowse::add, noSpotlight(asked::add), now = { now })
    private val menu = TvSpot.Menu(TvPlace.SPOTLIGHT)

    private fun opened() {
        model.openingEnded()
        model.focus(menu)
        model.press()
        model.showSpotlight(spotlight())
        asked.clear()
    }

    private fun move(vararg ways: TvMove) = ways.forEach(model::move)

    private fun focus(
        row: Int,
        index: Int,
    ) = SpotlightIntent.Focus(SpotlightRows[row].id, SpotlightRows[row].streams[index].key)

    private val onWatch = SpotlightIntent.Focus("live", stream = null)

    @Test
    fun itOpensOnWatchAndOnePressPlaysTheChannelShown() {
        model.openingEnded()
        model.focus(menu)
        model.press()
        assertEquals(TvSpot.Loading, model.focused)
        assertEquals(TvPlace.SPOTLIGHT, model.followed)

        model.showSpotlight(spotlight())
        assertEquals(TvSpot.Watch, model.focused)
        val watched = mutableListOf<Stream>()
        model.onWatch = watched::add
        model.press()
        assertEquals(listOf(channel(0)), watched)
        assertNull(model.followed)
        model.streamClosed()
        assertEquals(TvSpot.Watch, model.focused)
    }

    @Test
    fun theCoreIsToldWhereTheFocusIsAndThatWatchIsOnNoChannel() {
        opened()
        move(TvMove.DOWN, TvMove.RIGHT, TvMove.DOWN, TvMove.UP, TvMove.UP)
        assertEquals(TvSpot.Watch, model.focused)
        assertEquals(listOf(focus(0, 0), focus(0, 1), focus(1, 0), focus(0, 1), onWatch), asked)
    }

    @Test
    fun aRowIsEnteredWhereItWasLeft() {
        opened()
        move(TvMove.DOWN, TvMove.RIGHT, TvMove.RIGHT, TvMove.DOWN)
        assertEquals(inRow(1, 0), model.focused)
        move(TvMove.RIGHT, TvMove.UP)
        assertEquals(inRow(0, 2), model.focused)
        move(TvMove.UP, TvMove.DOWN)
        assertEquals(inRow(0, 2), model.focused)
    }

    @Test
    fun atTheEdgesThereIsNothingAndToTheLeftTheMenu() {
        opened()
        // "Go to channel" isn't ready.
        move(TvMove.RIGHT, TvMove.UP)
        assertEquals(TvSpot.Watch, model.focused)
        move(TvMove.LEFT)
        assertEquals(menu, model.focused)
        move(TvMove.RIGHT)
        assertEquals(TvSpot.Watch, model.focused)

        repeat(9) { move(TvMove.DOWN) }
        assertEquals(inRow(5, 0), model.focused)
        repeat(25) { move(TvMove.RIGHT) }
        assertEquals(inRow(5, 19), model.focused)
        repeat(20) { move(TvMove.LEFT) }
        assertEquals(menu, model.focused)
        move(TvMove.RIGHT)
        assertEquals(inRow(5, 0), model.focused)
    }

    @Test
    fun aRefreshOfTheNumbersMovesNothingAndAsksNothing() {
        opened()
        move(TvMove.DOWN, TvMove.DOWN, TvMove.RIGHT)
        asked.clear()
        val before = model.spotlight.shelves

        val later = SpotlightRows.map { row -> row.copy(streams = row.streams.map { it.copy(viewers = 7) }) }
        model.showSpotlight(spotlight(later))

        assertEquals(inRow(1, 1), model.focused)
        assertEquals(before, model.spotlight.shelves)
        assertEquals(emptyList<SpotlightIntent>(), asked)
    }

    @Test
    fun whenTheFocusedChannelHasGoneTheOneInItsPlaceIsShownBig() {
        opened()
        move(TvMove.DOWN, TvMove.RIGHT)
        asked.clear()
        val first = SpotlightRows[0]
        val without = first.copy(streams = first.streams - first.streams[1])
        model.showSpotlight(spotlight(listOf(without) + SpotlightRows.drop(1)))
        assertEquals(inRow(0, 2), model.focused)
        assertEquals(listOf(focus(0, 2)), asked)
    }

    @Test
    fun aRowOnItsWayCanHaveTheFocusAndHandsItToItsFirstChannel() {
        opened()
        val waiting = row("Just Chatting", emptyList())
        model.showSpotlight(spotlight(listOf(SpotlightRows[0], waiting)))
        move(TvMove.DOWN)
        asked.clear()
        move(TvMove.DOWN)
        assertEquals(TvSpot.InRow(waiting.id, card = null), model.focused)
        assertEquals(listOf(SpotlightIntent.Focus(waiting.id, stream = null)), asked)
        move(TvMove.RIGHT)
        model.onWatch = {}
        model.press()
        assertFalse(model.isWatching)

        model.showSpotlight(spotlight())
        assertEquals(inRow(1, 0), model.focused)
        assertEquals(focus(1, 0), asked.last())
    }

    @Test
    fun whileTheMenuIsOpenNothingTakesTheFocusOrChangesTheBigChannel() {
        opened()
        move(TvMove.DOWN, TvMove.LEFT)
        asked.clear()
        model.showSpotlight(noSpotlight(LivePage.Offline))
        assertEquals(menu, model.focused)
        assertEquals(emptyList<SpotlightIntent>(), asked)
        move(TvMove.RIGHT)
        assertEquals(TvSpot.Answer, model.focused)
    }

    private val oneDown = spotlight(page = LivePage.Channels(notResponding = Platform.KICK))

    @Test
    fun upFromWatchIsTryAgain() {
        opened()
        model.showSpotlight(oneDown)
        assertEquals(TvSpot.Watch, model.focused)
        move(TvMove.UP, TvMove.UP)
        assertEquals(TvSpot.TryAgain, model.focused)
        asked.clear()
        model.press()
        assertEquals(listOf<SpotlightIntent>(SpotlightIntent.Retry(Platform.KICK)), asked)

        move(TvMove.LEFT)
        assertEquals(menu, model.focused)
        move(TvMove.RIGHT, TvMove.DOWN)
        assertEquals(TvSpot.Watch, model.focused)
    }

    @Test
    fun whenTheMessageGoesTheFocusIsOnWatch() {
        opened()
        model.showSpotlight(oneDown)
        move(TvMove.UP)
        model.showSpotlight(spotlight())
        assertEquals(TvSpot.Watch, model.focused)
        // The next one doesn't take it back.
        model.showSpotlight(oneDown)
        assertEquals(TvSpot.Watch, model.focused)

        move(TvMove.UP, TvMove.LEFT)
        model.showSpotlight(spotlight())
        model.showSpotlight(oneDown)
        move(TvMove.RIGHT)
        assertEquals(TvSpot.Watch, model.focused)
    }

    @Test
    fun aMessageHasOneAnswerAndLeadsBackToWatch() {
        opened()
        move(TvMove.DOWN)
        model.showSpotlight(noSpotlight(LivePage.Offline))
        assertEquals(TvSpot.Answer, model.focused)
        // There is no header here.
        move(TvMove.UP)
        assertEquals(TvSpot.Answer, model.focused)
        asked.clear()
        model.press()
        assertEquals(listOf<SpotlightIntent>(SpotlightIntent.Refresh), asked)
        assertEquals(emptyList<TopLiveIntent>(), askedOfBrowse)
        model.showSpotlight(noSpotlight(LivePage.Loading))
        assertEquals(TvSpot.Loading, model.focused)
        model.showSpotlight(spotlight())
        assertEquals(TvSpot.Watch, model.focused)
    }

    /** Rows whose channels are still on their way. */
    private val named = SpotlightRows.drop(1).map { it.copy(streams = emptyList(), loading = true) }
    private val message = LivePage.NotResponding(platform = null)

    /** After a failed start the core leaves the first row out until it has channels. The others can be there before. */
    private val comingBack =
        mapOf(
            "the categories first" to
                listOf(spotlight(named, page = message), spotlight(SpotlightRows.drop(1)), spotlight()),
            "one category first" to
                listOf(
                    spotlight(named, page = message),
                    spotlight(SpotlightRows.slice(1..1) + named.drop(1)),
                    spotlight(),
                ),
            "the first row first" to
                listOf(spotlight(SpotlightRows.take(1)), spotlight(SpotlightRows.take(1) + named), spotlight()),
            "all at once" to listOf(spotlight()),
        )

    private fun startedWithNothing() {
        model.openingEnded()
        model.focus(menu)
        model.press()
        model.showSpotlight(noSpotlight(message))
        assertEquals(TvSpot.Answer, model.focused)
        model.press()
    }

    @Test
    fun afterTryAgainThePageStartsAtItsTopInWhateverOrderTheRowsCome() {
        comingBack.forEach { (order, states) ->
            startedWithNothing()
            states.forEach(model::showSpotlight)

            assertEquals(order, TvSpot.Watch, model.focused)
            assertEquals(order, 0, model.spotlight.shelves.row)
            assertEquals(order, TvBackStep.TO_RAIL, model.back)
            move(TvMove.DOWN)
            assertEquals(order, inRow(0, 0), model.focused)
        }
    }

    @Test
    fun aRowThatComesInAboveMovesNobodyWhoIsInTheRows() {
        startedWithNothing()
        model.showSpotlight(spotlight(SpotlightRows.drop(1)))
        move(TvMove.DOWN, TvMove.RIGHT)
        assertEquals(inRow(1, 1), model.focused)
        asked.clear()

        model.showSpotlight(spotlight())

        assertEquals(inRow(1, 1), model.focused)
        assertEquals(1, model.spotlight.shelves.row)
        assertEquals(emptyList<SpotlightIntent>(), asked)
        move(TvMove.UP)
        assertEquals(inRow(0, 0), model.focused)
    }

    @Test
    fun backGoesToTheFirstRowThenTheMenuThenOut() {
        opened()
        move(TvMove.DOWN, TvMove.RIGHT, TvMove.DOWN, TvMove.DOWN, TvMove.DOWN)
        assertEquals(TvBackStep.FIRST_ROW, model.back)
        model.goBack()
        assertEquals(inRow(0, 1), model.focused)
        assertEquals(focus(0, 1), asked.last())
        assertEquals(TvBackStep.TO_RAIL, model.back)
        model.goBack()
        assertEquals(menu, model.focused)
        assertEquals(TvBackStep.EXIT, model.back)
    }

    @Test
    fun watchBelongsToTheFirstRow() {
        opened()
        assertEquals(TvBackStep.TO_RAIL, model.back)
        // A screen reader can go there from any row.
        repeat(4) { move(TvMove.DOWN) }
        model.focus(TvSpot.Watch)
        assertEquals(0, model.spotlight.shelves.row)
    }

    @Test
    fun aPressOnACardPlaysItAndComesBackToIt() {
        opened()
        move(TvMove.DOWN, TvMove.DOWN, TvMove.RIGHT)
        val watched = mutableListOf<Stream>()
        model.onWatch = watched::add
        model.press()
        assertEquals(listOf(channel(21)), watched)
        model.streamClosed()
        assertEquals(inRow(1, 1), model.focused)
    }

    @Test
    fun eachPageKeepsItsOwnPlace() {
        opened()
        move(TvMove.DOWN, TvMove.DOWN, TvMove.LEFT, TvMove.DOWN, TvMove.DOWN)
        model.press()
        assertEquals(TvPlace.BROWSE, model.followed)
        move(TvMove.DOWN)
        val inBrowse = model.focused
        // Nothing that arrives for a page out of sight moves the focus.
        model.showSpotlight(noSpotlight(LivePage.Offline))
        assertEquals(inBrowse, model.focused)
        model.showSpotlight(spotlight())
        model.focus(TvSpot.InRow(SpotlightRows[0].id, SpotlightRows[0].streams[0].key))
        assertEquals(inBrowse, model.focused)

        move(TvMove.LEFT, TvMove.UP, TvMove.UP)
        model.press()
        assertEquals(TvPlace.SPOTLIGHT, model.place)
        assertEquals(inRow(0, 0), model.focused)
    }

    @Test
    fun afterHalfAnHourItOpensOnWatchAndTheFirstChannelAgain() {
        opened()
        move(TvMove.DOWN, TvMove.RIGHT, TvMove.DOWN)
        asked.clear()
        model.wentAway()
        now += 30.minutes.inWholeMilliseconds
        model.cameBack()
        assertEquals(TvPlace.BROWSE, model.place)
        assertEquals(listOf(focus(0, 0)), asked)
        model.focus(menu)
        model.press()
        assertEquals(TvSpot.Watch, model.focused)
        assertEquals(0, model.spotlight.shelves.row)
        assertEquals(
            channel(0).key,
            model.spotlight.shelves.current
                ?.focusedId,
        )
    }
}
