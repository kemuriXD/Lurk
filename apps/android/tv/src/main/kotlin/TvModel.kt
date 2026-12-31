package io.github.kemurixd.lurk.android.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.ViewModel
import io.github.kemurixd.lurk.android.common.ui.PlacesOnScreen
import io.github.kemurixd.lurk.android.common.ui.PreviewFlight
import io.github.kemurixd.lurk.android.tv.spotlight.SpotlightPage
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.SpotlightUiState
import io.github.kemurixd.lurk.feature.browse.TopLiveIntent
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.common.TvBackStep
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.common.startsFresh
import io.github.kemurixd.lurk.feature.common.tvBack

/**
 * Where the viewer is in the TV app: the place in the menu, what has the focus, and what a press of Back does.
 *
 * What has the focus is decided here and not by the system, which gives it up when the thing that has it is no longer
 * drawn. So there is always something focused, also far down a list whose rows come and go, and a refresh that
 * arrives in the middle of a held key takes nothing away.
 *
 * It outlives the screen, so a change of the TV's picture mode leaves everything where it was. [now] is a clock that
 * counts while the device sleeps. It has one function for each thing the viewer or the system can do, hence the
 * suppression.
 */
@Suppress("TooManyFunctions")
internal class TvModel(
    live: TopLiveUiState,
    private val onIntent: (TopLiveIntent) -> Unit,
    val spotlight: SpotlightPage,
    private val now: () -> Long,
) : ViewModel() {
    /** The way between a card and its stream, and where the cards are. */
    val flight = PreviewFlight(PIECES)
    val places = PlacesOnScreen()

    /** Where the picture was that the open stream came out of. */
    private var cameFrom: Rect? = null

    /** What Browse shows. */
    var live by mutableStateOf(live)
        private set
    var place by mutableStateOf(TvPlace.BROWSE)
        private set
    var isOpening by mutableStateOf(true)
        private set

    /** A stream is on screen instead of the lists. It has the focus then. */
    var isWatching by mutableStateOf(false)
        private set
    var focused by mutableStateOf<TvSpot>(TvSpot.Loading)
        private set

    /** What had the focus when the key went down. A press that ends somewhere else, or began in a stream, is none. */
    var pressed by mutableStateOf<TvSpot?>(null)
    var grid by mutableStateOf(RowScroll())
        private set
    private var leftAt by mutableStateOf<Long?>(null)

    /** What had the focus last above the list of Browse, or null when it was in the list itself. */
    private var aboveList by mutableStateOf<TvSpot?>(null)

    /** Opens a stream; the lists stay as they are until [streamClosed]. While null a press on a card does nothing. */
    var onWatch: ((Stream) -> Unit)? = null

    /** Closes the open stream, or the one that is only on its way. */
    var onLeaveStream: () -> Unit = {}

    /** Whether a stream plays or is on its way. */
    var isPlaying: () -> Boolean = { false }

    /** The place whose page is loaded and refreshed: the one that can be seen. */
    val followed: TvPlace? get() = place.takeIf { leftAt == null && !isWatching }

    val isMenuOpen: Boolean get() = focused is TvSpot.Menu

    /** The service whose part of the list is missing, or whose next page is. */
    val notResponding: Platform?
        get() = (live.page as? LivePage.Channels)?.let { it.notResponding ?: live.loadMoreErrors.keys.firstOrNull() }

    /** The service that the small message of this page is about, or null without one. */
    val message: Platform?
        get() =
            when (place) {
                TvPlace.SPOTLIGHT -> spotlight.notResponding
                TvPlace.BROWSE -> notResponding
                else -> null
            }

    /** Where the focus goes on Browse below the header. */
    val home: TvSpot
        get() =
            when (live.page) {
                LivePage.Loading -> TvSpot.Loading
                is LivePage.Channels -> grid.focusedId?.let(TvSpot::Card) ?: TvSpot.Loading
                else -> TvSpot.Answer
            }

    /** Where the focus stands on the page, or comes back to. */
    val onPage: TvSpot
        get() =
            when (place) {
                TvPlace.SPOTLIGHT -> spotlight.spot
                TvPlace.BROWSE -> aboveList ?: home
                else -> TvSpot.BrowseLive
            }

    /** What a press of Back does now. Leaving a stream and what lies over it is up to them. */
    val back: TvBackStep
        get() =
            tvBack(
                layerOpen = false,
                watching = isWatching,
                onFirstRow = isAtFirstRow,
                onRail = isMenuOpen,
            )

    private val isAtFirstRow: Boolean
        get() =
            when (place) {
                TvPlace.SPOTLIGHT -> spotlight.isAtFirstRow
                TvPlace.BROWSE -> grid.isAtFirstRow || onPage !is TvSpot.Card
                else -> true
            }

    /** Takes in what the list has become. The focus stays with the page it is on. */
    fun show(state: TopLiveUiState) {
        live = state
        grid = grid.update(state.wholeRows())
        if (aboveList == TvSpot.TryAgain && notResponding == null) leaveMessage()
        if (!isMenuOpen) focused = onPage
    }

    /** The message has gone from under the focus. It was reached from the first row, whose first card gets it now. */
    private fun leaveMessage() {
        aboveList = null
        if (grid.isAtFirstRow) grid.ids.firstOrNull()?.let { grid = grid.focus(it) }
    }

    /** Takes in what Spotlight has become. The core is told when that puts the focus on something else. */
    fun showSpotlight(state: SpotlightUiState) {
        spotlight.show(state)
        if (place == TvPlace.SPOTLIGHT && !isMenuOpen && focused != onPage) focus(onPage)
    }

    /** Gives the focus to [spot] if it is there to have it. */
    fun focus(spot: TvSpot) {
        if (isWatching || !stands(spot)) return
        focused = spot
        if (spot is TvSpot.Menu) return
        when (place) {
            TvPlace.SPOTLIGHT -> spotlight.focus(spot)
            TvPlace.BROWSE -> focusInBrowse(spot)
            else -> Unit
        }
    }

    private fun focusInBrowse(spot: TvSpot) {
        aboveList = spot.takeIf { it == TvSpot.LiveChannels || it is TvSpot.Filter || it == TvSpot.TryAgain }
        if (spot is TvSpot.Card) {
            grid = grid.focus(spot.id)
            loadAhead()
        }
    }

    fun move(way: TvMove) {
        next(way)?.let(::focus)
    }

    fun press(spot: TvSpot = focused) {
        if (isWatching || !stands(spot)) return
        // A screen reader can press what doesn't have the focus.
        if (spot != focused) focus(spot)
        when (spot) {
            is TvSpot.Menu -> open(spot.place)
            is TvSpot.Filter -> choose(spot)
            is TvSpot.Card -> watch(live.streams.firstOrNull { it.key == spot.id }, spot)
            TvSpot.Watch, is TvSpot.InRow -> watch(spotlight.stream(spot), spot)
            TvSpot.Answer -> if (place == TvPlace.SPOTLIGHT) spotlight.answer() else answer()
            TvSpot.TryAgain -> tryAgain()
            TvSpot.BrowseLive -> open(TvPlace.BROWSE)
            TvSpot.LiveChannels, TvSpot.Loading -> Unit
        }
    }

    fun goBack() {
        when (back) {
            TvBackStep.FIRST_ROW -> {
                if (place == TvPlace.SPOTLIGHT) spotlight.toFirstRow() else grid = grid.toFirstRow()
                focus(onPage)
            }

            TvBackStep.TO_RAIL -> {
                focus(TvSpot.Menu(place))
            }

            // Its page does this itself once it is there.
            TvBackStep.LEAVE_STREAM -> {
                onLeaveStream()
                streamClosed()
            }

            TvBackStep.CLOSE_LAYER, TvBackStep.EXIT -> {
                Unit
            }
        }
    }

    fun openingEnded() {
        isOpening = false
    }

    /** The stream is off the screen. The focus goes back to its card, or to the one in its place. */
    fun streamClosed() {
        if (!isWatching) return
        isWatching = false
        pressed = null
        focused = onPage
        val channel = flight.channel
        // After another channel was switched to, the card isn't its own.
        val isThere = onPage.channel == channel
        flight.close(expected = cameFrom.takeIf { isThere }) { onPage.takeIf { isThere }?.let { places.of(it.tag) } }
    }

    fun wentAway() {
        leftAt = now()
    }

    /** After a long time away with nothing playing everything starts afresh. */
    fun cameBack() {
        val left = leftAt ?: return
        leftAt = null
        if (!startsFresh(now() - left, isPlaying())) return
        if (isWatching) {
            onLeaveStream()
            isWatching = false
            pressed = null
        }
        flight.land(open = false)
        grid = grid.startOver()
        aboveList = null
        spotlight.startOver()
        open(TvPlace.BROWSE)
    }

    private fun open(place: TvPlace) {
        this.place = place
        focused = onPage
    }

    private fun choose(spot: TvSpot.Filter) {
        if (spot.filter != live.filter) grid = grid.startOver()
        onIntent(TopLiveIntent.SelectFilter(spot.filter))
    }

    /** Asks the service of the message again, and only that one. While it is being asked a press does nothing. */
    private fun tryAgain() {
        val platform = message ?: return
        when {
            place == TvPlace.SPOTLIGHT -> spotlight.tryAgain(platform)
            platform !in live.retrying -> onIntent(TopLiveIntent.Retry(platform))
        }
    }

    private fun answer() {
        grid = grid.startOver()
        val other = (live.page as? LivePage.Quiet)?.instead
        onIntent(if (other == null) TopLiveIntent.Refresh else TopLiveIntent.SelectFilter(other.filter))
    }

    private fun watch(
        stream: Stream?,
        from: TvSpot,
    ) {
        val open = onWatch
        if (isOpening || stream == null || open == null) return
        isWatching = true
        cameFrom = places.of(from.tag)
        flight.open(cameFrom, stream.thumbnailUrl, stream.key)
        open(stream)
    }

    /** Asks for the next page in good time. One that failed is asked for again with the next press. */
    private fun loadAhead() {
        if (!grid.isNearEnd) return
        val failed = live.loadMoreErrors.keys
        when {
            failed.isNotEmpty() -> (failed - live.retrying).forEach { onIntent(TopLiveIntent.Retry(it)) }
            live.canLoadMore && !live.loadingMore -> onIntent(TopLiveIntent.LoadMore)
        }
    }

    /** Whether this is there to be focused now. */
    private fun stands(spot: TvSpot): Boolean =
        when (spot) {
            is TvSpot.Menu -> spot.place.isReady
            TvSpot.BrowseLive -> place == TvPlace.FOLLOWING
            TvSpot.TryAgain -> message != null
            TvSpot.LiveChannels, is TvSpot.Filter -> place == TvPlace.BROWSE
            is TvSpot.Card -> place == TvPlace.BROWSE && home is TvSpot.Card && spot.id in grid.ids
            TvSpot.Watch, is TvSpot.InRow -> place == TvPlace.SPOTLIGHT && spotlight.stands(spot)
            TvSpot.Loading, TvSpot.Answer -> onPage == spot || (place == TvPlace.BROWSE && home == spot)
        }
}

/**
 * The channels to show. While more can be loaded, a last row that isn't full waits for the next page: moving down into
 * it would lead to another column.
 */
private fun TopLiveUiState.wholeRows(): List<String> {
    val ids = streams.map { it.key }
    val whole = ids.size - ids.size % RowScroll.COLUMNS
    return if (canLoadMore && whole > 0) ids.take(whole) else ids
}

/** The channel whose picture opens from here. */
private val TvSpot.channel: String?
    get() =
        when (this) {
            is TvSpot.Card -> id
            is TvSpot.InRow -> card
            else -> null
        }

private val Platform.filter: PlatformFilter
    get() =
        when (this) {
            Platform.TWITCH -> PlatformFilter.TWITCH
            Platform.KICK -> PlatformFilter.KICK
        }
