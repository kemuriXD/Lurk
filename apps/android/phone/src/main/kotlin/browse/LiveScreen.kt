package io.github.kemurixd.lurk.android.phone.browse

import android.os.SystemClock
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
    when (state.page) {
        is LivePage.Channels, LivePage.Loading -> {
            Channels(state, onIntent, onOpenStream, list, room, modifier)
        }

        else -> {
            Box(modifier.fillMaxSize()) {
                StatePage(state.page, onIntent, onSelectFilter)
                Column(Modifier.padding(top = top)) {
                    PageHeader(stringResource(CommonR.string.tab_browse))
                    PageTabs()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Channels(
    state: TopLiveUiState,
    onIntent: (TopLiveIntent) -> Unit,
    onOpenStream: (Stream) -> Unit,
    list: LazyListState,
    room: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val pull = rememberPullToRefreshState()
    val pulled by remember(pull) { derivedStateOf { pull.distanceFraction > 0f } }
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
    Box(
        modifier
            .fillMaxSize()
            .padding(top = room.calculateTopPadding())
            .pullToRefresh(state.refreshing, pull, onRefresh = { onIntent(TopLiveIntent.Refresh) }),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(bottom = room.calculateBottomPadding()),
        ) {
            item("header") { PageHeader(stringResource(CommonR.string.tab_browse)) }
            stickyHeader("tabs") { PageTabs() }
            if (state.refreshing || pulled) {
                item("refreshing") { Refreshing(shown = { if (state.refreshing) 1f else pull.distanceFraction }) }
            }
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
                        StreamRow(stream, onClick = { press(stream) }, Modifier.padding(RowPadding))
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

/** Rows stand 100 apart. */
private val RowPadding =
    PaddingValues(
        start = SpaceTokens.Phone.margin,
        end = SpaceTokens.Phone.margin,
        bottom = SpaceTokens.Phone.rowStep - SpaceTokens.Phone.rowHeight,
    )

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
