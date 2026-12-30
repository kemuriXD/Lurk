package io.github.kemurixd.lurk.android.tv.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.TvCard
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.BuildTurns
import io.github.kemurixd.lurk.android.tv.RowScroll
import io.github.kemurixd.lurk.android.tv.TvBlock
import io.github.kemurixd.lurk.android.tv.TvModel
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.cardShapes
import io.github.kemurixd.lurk.android.tv.rememberBuilt
import io.github.kemurixd.lurk.android.tv.rememberFocused
import io.github.kemurixd.lurk.android.tv.rememberMinute
import io.github.kemurixd.lurk.android.tv.rowScroll
import io.github.kemurixd.lurk.android.tv.tag
import io.github.kemurixd.lurk.android.tv.tvSpot
import io.github.kemurixd.lurk.android.tv.without
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.key
import kotlin.math.roundToInt
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val LOADING_ROWS = 3

/**
 * How much of the top is solid, and where rows that go by begin to disappear under the header. The names of the row
 * above end at the first, and the chosen card, which has grown, begins below the second.
 */
private const val EDGE_SOLID = 68f
private const val EDGE = 80f

/** The channels, three to a row. Only those around the focus are drawn. */
@Composable
internal fun TvGrid(
    model: TvModel,
    now: () -> Long,
    modifier: Modifier = Modifier,
    room: () -> Float = { 0f },
) {
    val minute = rememberMinute(now)
    val space = SpaceTokens.Tv
    val grid = model.grid
    val streams = model.live.streams
    val turns = remember { BuildTurns() }
    val built =
        rememberBuilt(grid.drawn, grid.seen, spare = RowScroll.COLUMNS, turns, grid.index) { !model.flight.isFlying }
    val missing = grid.seen.filter { it !in built && it in streams.indices }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .padding(start = space.contentStart, top = space.firstRow)
                .offset { IntOffset(0, (room() * space.messageRoom.toPx()).roundToInt()) }
                .rowScroll(grid, space.channelStep)
                .cardShapes(missing) { gridPlace(it) },
        ) {
            // Nothing may stand between the loop and the key, not even a "continue": the cards would lose their key
            // and be built anew with every row.
            for (index in (built.first..minOf(built.last, streams.lastIndex)).without(model.flight.cleared)) {
                key(streams[index].key) { GridCard(streams[index], index, model, minute) }
            }
        }
        Edge(room)
    }
}

private fun gridPlace(index: Int) =
    DpOffset(
        SpaceTokens.Tv.cardStep * (index % RowScroll.COLUMNS),
        SpaceTokens.Tv.channelStep * (index / RowScroll.COLUMNS),
    )

/** One channel in its place. On its own, so that a step through the list composes nothing of the cards that stay. */
@Composable
private fun GridCard(
    stream: Stream,
    index: Int,
    model: TvModel,
    now: () -> Long,
) {
    val place = gridPlace(index)
    val spot = remember(stream.key) { TvSpot.Card(stream.key) }
    // Not asked of the model while drawing: then every card would be drawn anew with every move of the focus.
    val focused by model.rememberFocused(spot)
    TvCard(
        stream,
        focused = { focused },
        now,
        Modifier
            .offset(place.x, place.y)
            .tvSpot(spot, model),
        place = spot.tag,
    )
}

@Composable
private fun Edge(room: () -> Float) {
    val background = Tokens.color.background
    val fade =
        remember(background) {
            Brush.verticalGradient(
                EDGE_SOLID / EDGE to background,
                1f to background.copy(alpha = 0f),
            )
        }
    val space = SpaceTokens.Tv.messageRoom
    // It begins as far above the screen as a message moves it down.
    Column(Modifier.graphicsLayer { translationY = room() * space.toPx() }.offset(y = -space)) {
        Spacer(Modifier.fillMaxWidth().height(space).background(background))
        Spacer(Modifier.fillMaxWidth().height(EDGE.dp).background(fade))
    }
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
            repeat(RowScroll.COLUMNS) { column ->
                LoadingCard(Modifier.offset(space.cardStep * column, space.channelStep * row))
            }
        }
    }
}

@Composable
private fun LoadingCard(modifier: Modifier = Modifier) {
    val colors = Tokens.color
    val space = SpaceTokens.Tv
    Column(modifier) {
        TvBlock(space.pictureWidth, space.pictureHeight, space.pictureCorner, colors.surface)
        Spacer(Modifier.height(13.dp))
        TvBlock(110.dp, 12.dp, 5.dp, colors.surfaceHigh)
        Spacer(Modifier.height(8.dp))
        TvBlock(70.dp, 10.dp, 5.dp, colors.surface)
    }
}
