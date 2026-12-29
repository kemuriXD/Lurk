package io.github.kemurixd.lurk.android.phone.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.Spinner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The name tests find the circle by. */
internal const val PULL_CIRCLE = "pull-circle"

/** What opens above the page, with the circle in it. */
private val ROOM = 44.dp
private val CIRCLE = 28.dp
private val CIRCLE_TOP = 8.dp
private val SPINNER = 21.dp

/** How long a pull waits for the loading to begin, before it counts as done. */
private const val BEGIN_MILLIS = 500L

/**
 * A page that goes down as a whole when its list is pulled at the top, and shows a circle above its name until the new
 * list is there. Only a pull does that: [refreshing] by itself shows nothing. [top] is the system's part of the screen,
 * which the circle stays clear of.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PullPage(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    enabled: Boolean,
    top: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val pull = rememberPullToRefreshState()
    var asked by remember { mutableStateOf(false) }
    val isLoading by rememberUpdatedState(refreshing)
    LaunchedEffect(asked) {
        if (asked) {
            withTimeoutOrNull(BEGIN_MILLIS) { snapshotFlow { isLoading }.first { it } }
            snapshotFlow { isLoading }.first { !it }
            asked = false
        }
    }
    val isOpen by remember(pull) { derivedStateOf { pull.distanceFraction > 0f } }
    Box(
        modifier
            .fillMaxSize()
            .pullToRefresh(
                isRefreshing = asked,
                state = pull,
                enabled = enabled,
                onRefresh = {
                    asked = true
                    if (!isLoading) onRefresh()
                },
            ),
    ) {
        if (isOpen) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = top + CIRCLE_TOP)
                    // It comes down with the page, out of nothing.
                    .graphicsLayer {
                        translationY = (pull.open() - 1f) * ROOM.toPx()
                        alpha = pull.open()
                    }.size(CIRCLE)
                    .testTag(PULL_CIRCLE),
                contentAlignment = Alignment.Center,
            ) { Spinner(Modifier.size(SPINNER)) }
        }
        // Read in the layer, so that a pull neither composes nor measures the page again.
        Box(Modifier.graphicsLayer { translationY = pull.open() * ROOM.toPx() }) { content() }
    }
}

/** How much of the room is open, from 0 to 1. */
@OptIn(ExperimentalMaterial3Api::class)
private fun PullToRefreshState.open(): Float = distanceFraction.coerceIn(0f, 1f)
