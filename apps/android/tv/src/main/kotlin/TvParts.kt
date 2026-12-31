package io.github.kemurixd.lurk.android.tv

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.FocusLook
import io.github.kemurixd.lurk.android.common.ui.PlatformBadge
import io.github.kemurixd.lurk.android.common.ui.capTrim
import io.github.kemurixd.lurk.android.common.ui.logo
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.common.ui.tvFocus
import io.github.kemurixd.lurk.core.model.Platform
import kotlinx.coroutines.delay
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** A page's title with what stands beside it. */
@Composable
internal fun TvHeader(
    title: String,
    modifier: Modifier = Modifier,
    beside: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .padding(start = SpaceTokens.Tv.contentStart, top = 30.dp)
            .width(SpaceTokens.Tv.contentWidth)
            .height(39.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            // With the space between the chips this makes 24.
            Modifier.padding(end = 16.dp).semantics { heading() },
            color = Tokens.color.text,
            style = TextTokens.Tv.page,
            maxLines = 1,
        )
        beside()
    }
}

private val CHIP_HEIGHT = 33.dp

/** A page tab or a filter. What is chosen is white, and the line around one says that it has the focus. */
@Composable
internal fun TvChip(
    title: String,
    chosen: Boolean,
    modifier: Modifier = Modifier,
    focused: () -> Boolean = { false },
) {
    val colors = Tokens.color
    Box(
        modifier
            .height(CHIP_HEIGHT)
            .tvFocus(FocusLook.OUTLINE, CHIP_HEIGHT / 2, gap = 3.dp, focused = focused)
            .background(if (chosen) colors.text else colors.surface, CircleShape)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(title, color = if (chosen) colors.onText else colors.text, style = TextTokens.Tv.chip, maxLines = 1)
    }
}

private val PILL_HEIGHT = 44.dp
private val MARKS_OVERLAP = 6.dp

/** A button of a message. The one with the focus is white. */
@Composable
internal fun TvPill(
    title: String,
    focused: Boolean,
    modifier: Modifier = Modifier,
    marks: List<Platform> = emptyList(),
    ground: Color = Tokens.color.surface,
) {
    val colors = Tokens.color
    Row(
        modifier
            .height(PILL_HEIGHT)
            .background(ground, CircleShape)
            .tvFocus(FocusLook.FILL, PILL_HEIGHT / 2, colors.text) { focused }
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (marks.isNotEmpty()) Marks(marks)
        Text(title, color = if (focused) colors.onText else colors.text, style = TextTokens.Tv.button, maxLines = 1)
    }
}

/** One service's mark in its own colour, or the badges of several, each lying a little over the one before. */
@Composable
private fun Marks(marks: List<Platform>) {
    val only = marks.singleOrNull()
    if (only == null) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(-MARKS_OVERLAP),
        ) { marks.forEach { PlatformBadge(it, size = 20.dp) } }
    } else {
        Icon(
            painterResource(only.logo),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (only == Platform.TWITCH) Tokens.color.twitch else Tokens.color.kick,
        )
    }
}

/** What a page says instead of a list, in the middle beside the menu, with equal gaps measured from the letters. */
@Composable
internal fun TvMessage(
    title: String,
    text: String?,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    buttons: @Composable RowScope.() -> Unit,
) {
    val quiet = Tokens.color.textQuiet
    Column(
        modifier.padding(start = SpaceTokens.Tv.contentStart).width(SpaceTokens.Tv.contentWidth).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(SpaceTokens.Tv.messageGap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(48.dp), tint = quiet)
        Text(
            title,
            Modifier.capTrim(TextTokens.Tv.message.fontSize).semantics { heading() },
            color = Tokens.color.text,
            style = TextTokens.Tv.message,
            textAlign = TextAlign.Center,
        )
        if (text != null) {
            Text(
                text,
                Modifier.width(460.dp).capTrim(TextTokens.Tv.body.fontSize),
                color = quiet,
                style = TextTokens.Tv.body,
                textAlign = TextAlign.Center,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), content = buttons)
    }
}

/** A part of the shape that a page has while it loads. */
@Composable
internal fun TvBlock(
    width: Dp,
    height: Dp,
    corner: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Spacer(modifier.size(width, height).background(color, RoundedCornerShape(corner)))
}

/**
 * The grey shapes of the [cards] that aren't built yet, each at its [place]. Drawn as one, since building shapes would
 * take as long as building cards.
 */
@Composable
internal fun Modifier.cardShapes(
    cards: List<Int>,
    place: (Int) -> DpOffset,
): Modifier {
    if (cards.isEmpty()) return this
    val color = Tokens.color.surface
    return drawBehind {
        cards.forEach { card ->
            val at = place(card)
            translate(at.x.toPx(), at.y.toPx()) { cardShape(color) }
        }
    }
}

@Suppress("MagicNumber")
private fun DrawScope.cardShape(color: Color) {
    val space = SpaceTokens.Tv
    val under = space.pictureHeight + 10.dp

    fun block(
        x: Dp,
        y: Dp,
        width: Dp,
        height: Dp,
        corner: Dp,
    ) = drawRoundRect(
        color,
        Offset(x.toPx(), y.toPx()),
        Size(width.toPx(), height.toPx()),
        CornerRadius(corner.toPx()),
    )
    block(0.dp, 0.dp, space.pictureWidth, space.pictureHeight, space.pictureCorner)
    block(0.dp, under, 34.dp, 34.dp, 17.dp)
    block(43.dp, under + 3.dp, 96.dp, 11.dp, 5.dp)
    block(43.dp, under + 21.dp, 64.dp, 9.dp, 4.dp)
}

private const val MINUTE_MILLIS = 60_000L

/** The time in milliseconds, anew with every full minute. */
@Composable
internal fun rememberMinute(now: () -> Long): () -> Long {
    val minute =
        produceState(now(), now) {
            while (true) {
                value = now()
                delay(MINUTE_MILLIS - value % MINUTE_MILLIS)
            }
        }
    return remember(minute) { { minute.value } }
}
