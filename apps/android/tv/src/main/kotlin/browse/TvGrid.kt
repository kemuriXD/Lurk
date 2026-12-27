package io.github.kemurixd.lurk.android.tv.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.TvCard
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.RowScroll
import io.github.kemurixd.lurk.android.tv.TvModel
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.rowScroll
import io.github.kemurixd.lurk.android.tv.tvSpot
import io.github.kemurixd.lurk.feature.common.key
import kotlinx.coroutines.delay
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val MINUTE_MILLIS = 60_000L
private const val LOADING_ROWS = 3
private val GAP = 16.dp

/** How much of the top is solid, and where rows that go by have quite disappeared under the header. */
private const val EDGE_SOLID = 76f
private const val EDGE = 88f

/** The channels, four to a row. Only those around the focus are drawn. */
@Composable
internal fun TvGrid(
    model: TvModel,
    now: () -> Long,
    modifier: Modifier = Modifier,
) {
    val minute by
        produceState(now(), now) {
            while (true) {
                value = now()
                delay(MINUTE_MILLIS - value % MINUTE_MILLIS)
            }
        }
    val space = SpaceTokens.Tv
    val grid = model.grid
    val streams = model.live.streams
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.padding(start = space.contentStart, top = space.firstRow).rowScroll(grid, space.channelStep),
        ) {
            for (index in grid.drawn) {
                val stream = streams.getOrNull(index) ?: continue
                key(stream.key) {
                    val spot = remember { TvSpot.Card(stream.key) }
                    TvCard(
                        stream,
                        focused = { model.focused == spot },
                        now = { minute },
                        Modifier
                            .offset(
                                x = (space.pictureWidth + GAP) * (index % RowScroll.COLUMNS),
                                y = space.channelStep * (index / RowScroll.COLUMNS),
                            )
                            // A layer of its own, so that a change of the focus doesn't record every card again.
                            .graphicsLayer()
                            .tvSpot(spot, model),
                    )
                }
            }
        }
        Edge()
    }
}

@Composable
private fun Edge() {
    val background = Tokens.color.background
    val fade =
        remember(background) {
            Brush.verticalGradient(
                EDGE_SOLID / EDGE to background,
                1f to background.copy(alpha = 0f),
            )
        }
    Spacer(Modifier.fillMaxWidth().height(EDGE.dp).background(fade))
}

/** The shape of the grid while its first page is on the way. */
@Composable
internal fun TvLoading(modifier: Modifier = Modifier) {
    val space = SpaceTokens.Tv
    val label = stringResource(CommonR.string.loading)
    Box(
        modifier
            .semantics { contentDescription = label }
            .fillMaxSize()
            .padding(start = space.contentStart, top = space.firstRow),
    ) {
        repeat(LOADING_ROWS) { row ->
            // What doesn't fit is cut by the screen.
            Row(Modifier.offset(y = space.channelStep * row), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                repeat(RowScroll.COLUMNS) { LoadingCard() }
            }
        }
    }
}

@Composable
private fun LoadingCard() {
    val colors = Tokens.color
    val space = SpaceTokens.Tv
    Column {
        Block(space.pictureWidth, space.pictureHeight, space.pictureCorner, colors.surface)
        Spacer(Modifier.height(13.dp))
        Block(110.dp, 12.dp, 5.dp, colors.surfaceHigh)
        Spacer(Modifier.height(8.dp))
        Block(70.dp, 10.dp, 5.dp, colors.surface)
    }
}

@Composable
private fun Block(
    width: Dp,
    height: Dp,
    corner: Dp,
    color: Color,
) {
    Spacer(Modifier.size(width, height).background(color, RoundedCornerShape(corner)))
}
