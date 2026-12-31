package io.github.kemurixd.lurk.android.phone.browse

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.InTurn
import io.github.kemurixd.lurk.android.common.ui.PageMessage
import io.github.kemurixd.lurk.android.common.ui.StreamRow
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.MESSAGE_CLEARANCE
import io.github.kemurixd.lurk.android.phone.PageHeader
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.TopLiveIntent
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val ROWS_AHEAD = 5
private const val SKELETON_ROWS = 8

/** Two presses closer together than this are meant as one. */
private const val SECOND_PRESS_MILLIS = 600L

/** The list of everything live, or the page that says why there is none. */
@Composable
internal fun LiveScreen(
    state: TopLiveUiState,
    onIntent: (TopLiveIntent) -> Unit,
    onSelectFilter: (PlatformFilter) -> Unit,
    onOpenStream: (Stream) -> Unit,
    list: LazyListState,
    room: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val top = room.calculateTopPadding()
    PullPage(state.refreshing, onRefresh = { onIntent(TopLiveIntent.Refresh) }, enabled = true, top, modifier) {
        when (state.page) {
            is LivePage.Channels, LivePage.Loading -> {
                Channels(state, onIntent, onOpenStream, list, room)
            }

            else -> {
                Box(Modifier.fillMaxSize()) {
                    StatePage(state.page, onIntent, onSelectFilter)
                    Column(Modifier.padding(top = top)) {
                        PageHeader(stringResource(CommonR.string.tab_browse))
                        PageTabs()
                    }
                }
            }
        }
    }
}

@Composable
private fun Channels(
    state: TopLiveUiState,
    onIntent: (TopLiveIntent) -> Unit,
    onOpenStream: (Stream) -> Unit,
    list: LazyListState,
    room: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var pressedAt by remember { mutableLongStateOf(-SECOND_PRESS_MILLIS) }
    val open by rememberUpdatedState(onOpenStream)
    val press =
        remember {
            { stream: Stream ->
                val now = SystemClock.uptimeMillis()
                if (now - pressedAt >= SECOND_PRESS_MILLIS) {
                    pressedAt = now
                    open(stream)
                }
            }
        }
    LoadingAhead(state, list, onIntent)
    UnderPageName(list, modifier.padding(top = room.calculateTopPadding())) { nameAndTabs ->
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(bottom = room.calculateBottomPadding()),
        ) {
            item("header") { Spacer(nameAndTabs) }
            val page = state.page
            val down = (page as? LivePage.Channels)?.notResponding
            if (down != null) {
                item("notice") { Notice(down, onRetry = { onIntent(TopLiveIntent.Retry(it)) }) }
            }
            if (page == LivePage.Loading) {
                items(SKELETON_ROWS, key = { "waiting $it" }) { SkeletonRow(it, Modifier.padding(RowPadding)) }
            } else {
                items(state.streams, key = { it.key }, contentType = { "stream" }) { stream ->
                    InTurn(waiting = { Spacer(Modifier.padding(RowPadding).height(SpaceTokens.Phone.rowHeight)) }) {
                        RowWithRoomBelow(stream, onClick = { press(stream) })
                    }
                }
                state.loadMoreErrors.keys.forEach { platform ->
                    item("more ${platform.name}") {
                        Notice(platform, onRetry = { onIntent(TopLiveIntent.Retry(it)) })
                    }
                }
            }
        }
    }
}

/**
 * The page's name goes up with the [list], the tabs stay at the top. Both lie over the list, which leaves them as much
 * room at its start as the modifier it is given takes up.
 *
 * As a sticky header the tabs would be one of the list's rows: a screen reader on its way up would go from the first
 * row in view to the tabs, and never scroll to the rows above.
 */
@Composable
private fun UnderPageName(
    list: LazyListState,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    var taken by remember { mutableIntStateOf(0) }
    val room = remember { Modifier.layout { _, _ -> layout(0, taken) {} } }
    // A finger that starts on them moves the list too.
    val moves = Modifier.scrollable(list, Orientation.Vertical, reverseDirection = true)
    Layout(
        listOf(
            { PageHeader(stringResource(CommonR.string.tab_browse), moves.readAs(NAME)) },
            { PageTabs(moves.readAs(TABS)) },
            { Box(Modifier.readAs(LIST)) { content(room) } },
        ),
        modifier.clipToBounds().semantics { isTraversalGroup = true },
    ) { (names, tabs, lists), constraints ->
        val name = names.single().measure(constraints.copy(minHeight = 0))
        val tab = tabs.single().measure(constraints.copy(minHeight = 0))
        taken = name.height + tab.height
        val rows = lists.single().measure(constraints)
        layout(rows.width, rows.height) {
            val gone = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset else taken
            rows.place(0, 0)
            name.place(0, -gone)
            tab.place(0, (name.height - gone).coerceAtLeast(0))
        }
    }
}

private const val NAME = 0f
private const val TABS = 1f
private const val LIST = 2f

/** A part that is read as a whole, in this order. */
private fun Modifier.readAs(place: Float): Modifier =
    semantics {
        isTraversalGroup = true
        traversalIndex = place
    }

/** Rows stand 100 apart. */
private val RowPadding =
    PaddingValues(
        start = SpaceTokens.Phone.margin,
        end = SpaceTokens.Phone.margin,
        bottom = SpaceTokens.Phone.rowStep - SpaceTokens.Phone.rowHeight,
    )

private val SideMargins = PaddingValues(horizontal = SpaceTokens.Phone.margin)
private val RoomBelow = PaddingValues(bottom = SpaceTokens.Phone.rowStep - SpaceTokens.Phone.rowHeight)

/**
 * A row, to which the room down to the next one belongs as well for a finger. Everything else sees only the row: a
 * screen reader frames it alone, and only it answers to a press.
 */
@Composable
private fun RowWithRoomBelow(
    stream: Stream,
    onClick: () -> Unit,
) {
    val presses = remember { MutableInteractionSource() }
    Box(Modifier.padding(SideMargins)) {
        Spacer(
            Modifier
                .matchParentSize()
                .clearAndSetSemantics {}
                .focusProperties { canFocus = false }
                .clickable(presses, indication = null, onClick = onClick),
        )
        StreamRow(stream, onClick, Modifier.padding(RoomBelow), presses)
    }
}

/** Asks for the next page while the end of the list is still a few rows away. */
@Composable
private fun LoadingAhead(
    state: TopLiveUiState,
    list: LazyListState,
    onIntent: (TopLiveIntent) -> Unit,
) {
    val near by remember(list) {
        derivedStateOf {
            val info = list.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last > 0 && last >= info.totalItemsCount - ROWS_AHEAD
        }
    }
    val ask by rememberUpdatedState(onIntent)
    val wanted = near && state.canLoadMore && state.page is LivePage.Channels
    LaunchedEffect(wanted, state.streams.size) {
        if (wanted && !state.loadingMore) ask(TopLiveIntent.LoadMore)
    }
}

@Composable
private fun StatePage(
    page: LivePage,
    onIntent: (TopLiveIntent) -> Unit,
    onSelectFilter: (PlatformFilter) -> Unit,
) {
    val fill = Modifier.fillMaxSize().padding(vertical = MESSAGE_CLEARANCE)
    val again = stringResource(CommonR.string.try_again)
    val refresh = { onIntent(TopLiveIntent.Refresh) }
    when (page) {
        LivePage.Offline -> {
            PageMessage(
                CommonR.drawable.ic_wifi_off,
                stringResource(CommonR.string.offline_title),
                stringResource(CommonR.string.offline_text),
                again,
                refresh,
                fill,
            )
        }

        is LivePage.NotResponding -> {
            val title =
                page.platform?.let { stringResource(CommonR.string.not_responding, it.label) }
                    ?: stringResource(CommonR.string.neither_responding)
            PageMessage(CommonR.drawable.ic_wifi_off, title, null, again, refresh, fill)
        }

        is LivePage.Quiet -> {
            QuietPage(page, onSelectFilter, refresh, fill)
        }

        // Drawn as lists.
        is LivePage.Channels, LivePage.Loading -> {
            Unit
        }
    }
}

@Composable
private fun QuietPage(
    page: LivePage.Quiet,
    onSelectFilter: (PlatformFilter) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title =
        page.on?.let { stringResource(CommonR.string.quiet_on, it.label) } ?: stringResource(CommonR.string.quiet)
    val other = page.instead
    if (other == null) {
        PageMessage(
            CommonR.drawable.ic_moon,
            title,
            null,
            stringResource(CommonR.string.try_again),
            onRefresh,
            modifier,
        )
    } else {
        PageMessage(
            title = title,
            text = stringResource(CommonR.string.quiet_instead, other.label),
            modifier = modifier,
            icon = CommonR.drawable.ic_moon,
        ) {
            WatchInstead(other, onSelectFilter)
        }
    }
}
