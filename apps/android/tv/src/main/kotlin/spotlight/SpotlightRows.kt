package io.github.kemurixd.lurk.android.tv.spotlight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import io.github.kemurixd.lurk.android.common.ui.TvCard
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.BuildTurns
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.android.tv.TvBlock
import io.github.kemurixd.lurk.android.tv.TvModel
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.cardShapes
import io.github.kemurixd.lurk.android.tv.rememberBuilt
import io.github.kemurixd.lurk.android.tv.rememberFocused
import io.github.kemurixd.lurk.android.tv.rememberMinute
import io.github.kemurixd.lurk.android.tv.rememberSlide
import io.github.kemurixd.lurk.android.tv.tag
import io.github.kemurixd.lurk.android.tv.tvSpot
import io.github.kemurixd.lurk.android.tv.without
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.SpotlightRow
import io.github.kemurixd.lurk.feature.common.key
import kotlin.math.abs
import kotlin.math.roundToInt
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Where the name of the row in its place stands, and its pictures below that. */
internal val ROW_TOP = SpaceTokens.Tv.spotlightTitle
private val PICTURES_BELOW = SpaceTokens.Tv.spotlightRow - ROW_TOP
private val CARD_STEP = SpaceTokens.Tv.spotlightCardStep

/** How much of the next row's name can be seen. */
private const val NEXT_NAME = 0.45f

/** The next row's name is this much closer to its pictures, so that it stays below the screen. */
private val NEXT_NAME_DOWN = 8.dp

/** A row that goes up has disappeared after this share of a step, before it lies on the buttons above. */
private const val GONE_AFTER = 0.25f

private const val LOADING_CARDS = 4

/**
 * The rows of live channels. Only the one in its place can be seen, with the name of the next below it. [now] is the
 * time in milliseconds.
 */
@Composable
internal fun SpotlightRows(
    model: TvModel,
    now: () -> Long,
    modifier: Modifier = Modifier,
) {
    val page = model.spotlight
    val shelves = page.shelves
    val minute = rememberMinute(now)
    val turns = remember { BuildTurns() }
    val slide = rememberSlide(shelves.row, shelves.leapt, within = 2)
    Box(modifier.fillMaxSize().rowWindow()) {
        // Nothing may stand between the loop and the key: the rows would lose their key and be built anew each time.
        for (place in shelves.drawn.filter { it in page.state.rows.indices }) {
            key(page.state.rows[place].id) {
                val row = page.state.rows[place]
                val below = remember(place, slide) { { place - slide() } }
                Box(
                    Modifier
                        .offset { IntOffset(0, (ROW_TOP + SpaceTokens.Tv.spotlightStep * below()).roundToPx()) }
                        .graphicsLayer { alpha = (1 + below() / GONE_AFTER).coerceIn(0f, 1f) },
                ) {
                    Name(row.category ?: stringResource(R.string.tv_live_now), below)
                    if (row.streams.isEmpty()) {
                        Waiting(
                            row.id,
                            model,
                        )
                    } else {
                        Cards(row, shelves.rows[place], isInPlace = place == shelves.row, turns, model, minute)
                    }
                }
            }
        }
    }
}

/** Cuts the rows off above and below. There the page is of one colour, which is drawn over them. */
@Suppress("MagicNumber")
@Composable
private fun Modifier.rowWindow(): Modifier {
    val page = Tokens.color.background
    return drawWithCache {
        val top = 280.dp.toPx()
        val bottom = 529.dp.toPx()
        val clear = page.copy(alpha = 0f)
        val atEnd =
            Brush.verticalGradient(
                0f to clear,
                5f / 11f to page,
                1f to page,
                startY = bottom,
                endY = size.height,
            )
        onDrawWithContent {
            clipRect(top = top) { this@onDrawWithContent.drawContent() }
            drawRect(atEnd, Offset(0f, bottom), Size(size.width, size.height - bottom))
        }
    }
}

/** The name of a row that is [below] its place by so many steps. */
@Composable
private fun Name(
    title: String,
    below: () -> Float,
) {
    Text(
        title,
        Modifier
            .offset(x = SpaceTokens.Tv.contentStart)
            .width(SpaceTokens.Tv.contentWidth)
            .height(23.dp)
            .wrapContentHeight(unbounded = true)
            .graphicsLayer {
                val away = below().coerceIn(0f, 1f)
                alpha = 1 - (1 - NEXT_NAME) * away
                translationY = NEXT_NAME_DOWN.toPx() * away
            }.semantics { heading() },
        color = Tokens.color.text,
        style = TextTokens.Tv.section,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The cards of a row, which run off the right edge of the screen. Unless it [isInPlace] none of them can be seen. */
@Composable
private fun Cards(
    row: SpotlightRow,
    shelf: Shelf,
    isInPlace: Boolean,
    turns: BuildTurns,
    model: TvModel,
    now: () -> Long,
) {
    val slide = rememberSlide(shelf.first, shelf.leapt, within = 2)
    val seen = if (isInPlace) shelf.seen else IntRange.EMPTY
    val built = rememberBuilt(shelf.drawn, seen, spare = 1, turns, shelf.index) { !model.flight.isFlying }
    val missing = seen.filter { it !in built && it in row.streams.indices }
    Box {
        Box(
            Modifier
                .offset {
                    IntOffset(-(slide() * CARD_STEP.toPx()).roundToInt(), PICTURES_BELOW.roundToPx())
                }.cardShapes(missing, ::rowPlace),
        ) {
            for (index in (built.first..minOf(built.last, row.streams.lastIndex)).without(model.flight.cleared)) {
                key(row.streams[index].key) { RowCard(row.streams[index], index, row.id, model, now) }
            }
        }
        BeforeMenu(slide)
    }
}

/**
 * Lets the cards of a row that go by disappear before the menu, in the page's colour. At rest there is little room for
 * that: the card before ends at 96, and the first one has grown to 99 when it is chosen. While the row slides the edge
 * becomes wide and soft. It is drawn once and only its layer is stretched.
 */
@Suppress("MagicNumber")
@Composable
private fun BeforeMenu(slide: () -> Float) {
    val page = Tokens.color.background
    Spacer(
        Modifier
            .offset(y = PICTURES_BELOW - 12.dp)
            .size(SOFT_EDGE, SpaceTokens.Tv.pictureHeight + 72.dp)
            .graphicsLayer {
                val at = slide()
                val away = CARD_STEP * abs(at - at.roundToInt())
                val open = (away / CLOSES_OVER).coerceAtMost(1f)
                val start = lerp(96.dp, 72.dp, open)
                val end = lerp(98.dp, 72.dp + SOFT_EDGE, open)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = start.toPx()
                scaleX = (end - start) / SOFT_EDGE
            }.drawWithCache {
                fun left(strength: Float) = page.copy(alpha = strength)
                val edge =
                    Brush.horizontalGradient(
                        0f to page,
                        0.2f to left(0.9f),
                        0.5f to left(0.5f),
                        0.8f to left(0.1f),
                        1f to left(0f),
                    )
                // To the left it goes on as the page, far enough for the edge of the screen when it isn't stretched.
                val before = size.width * 50
                onDrawBehind { drawRect(edge, Offset(-before, 0f), Size(before + size.width, size.height)) }
            },
    )
}

private val SOFT_EDGE = 72.dp

/** The edge closes over the last part of the way. */
private val CLOSES_OVER = 64.dp

private fun rowPlace(index: Int) = DpOffset(SpaceTokens.Tv.contentStart + CARD_STEP * index, 0.dp)

/** One channel in its place. On its own, so that a step through the row composes nothing of the cards that stay. */
@Composable
private fun RowCard(
    stream: Stream,
    index: Int,
    row: String,
    model: TvModel,
    now: () -> Long,
) {
    val spot = remember(row, stream.key) { TvSpot.InRow(row, stream.key) }
    // Not asked of the model while drawing: then every card would be drawn anew with every move of the focus.
    val focused by model.rememberFocused(spot)
    TvCard(
        stream,
        focused = { focused },
        now,
        Modifier
            .offset(x = rowPlace(index).x)
            .tvSpot(spot, model),
        place = spot.tag,
    )
}

/** A row that has not been answered yet. */
@Composable
private fun Waiting(
    row: String,
    model: TvModel,
) {
    val label = stringResource(CommonR.string.loading)
    LoadingCards(
        Modifier
            .offset(x = SpaceTokens.Tv.contentStart, y = PICTURES_BELOW)
            .tvSpot(TvSpot.InRow(row, card = null), model)
            .semantics { contentDescription = label },
    )
}

/** The shape of the whole page while nothing is known yet. */
@Composable
internal fun SpotlightLoading(modifier: Modifier = Modifier) {
    val label = stringResource(CommonR.string.loading)
    val color = Tokens.color.surface
    val start = SpaceTokens.Tv.contentStart
    Box(modifier.semantics { contentDescription = label }.fillMaxSize()) {
        Column(Modifier.offset(start, 58.dp), Arrangement.spacedBy(16.dp)) {
            TvBlock(96.dp, 14.dp, 7.dp, color)
            TvBlock(280.dp, 40.dp, 10.dp, color)
            TvBlock(360.dp, 16.dp, 8.dp, color)
            TvBlock(220.dp, 14.dp, 7.dp, color)
        }
        Box(Modifier.offset(y = ROW_TOP)) {
            Name(stringResource(R.string.tv_live_now), below = { 0f })
            LoadingCards(Modifier.offset(start, PICTURES_BELOW))
        }
    }
}

@Composable
private fun LoadingCards(modifier: Modifier = Modifier) {
    val space = SpaceTokens.Tv
    val color = Tokens.color.surface
    // What doesn't fit is cut by the screen.
    Row(modifier.wrapContentWidth(Alignment.Start, unbounded = true), Arrangement.spacedBy(16.dp)) {
        repeat(LOADING_CARDS) {
            Column {
                TvBlock(space.pictureWidth, space.pictureHeight, space.pictureCorner, color)
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvBlock(34.dp, 34.dp, 17.dp, color)
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        TvBlock(96.dp, 11.dp, 5.dp, color)
                        TvBlock(64.dp, 9.dp, 4.dp, color)
                    }
                }
            }
        }
    }
}
