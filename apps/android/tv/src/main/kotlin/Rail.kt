package io.github.kemurixd.lurk.android.tv

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import io.github.kemurixd.lurk.android.common.ui.FocusLook
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.notYet
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.common.ui.tvFocus
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val OPEN_MILLIS = 200
private val SIDE = 44.dp

/** The icons stand 11 further in than their boxes, 40 from the edge: some TVs cut off what is closer. */
private val START = 29.dp
private val OPEN_WIDTH = 252.dp
private val CORNER = 14.dp

/** Behind the button to sign in, and behind its picture. The focus changes neither. */
private val ButtonGround = Color(0xFF1D1F24)
private val PictureGround = Color(0x1AFFFFFF)
private val ButtonLine = 2.5.dp

/** The picture and the person in it, and both while the menu is open. */
private val PICTURE = SIDE
private val OPEN_PICTURE = 32.dp
private val PERSON = 26.dp
private val OPEN_PERSON = 20.dp

/** The menu on the left: a slim column of icons, which opens over the page while it has the focus. */
@Composable
internal fun Rail(
    model: TvModel,
    modifier: Modifier = Modifier,
) {
    val shown by animateFloatAsState(if (model.isMenuOpen) 1f else 0f, tween(OPEN_MILLIS), label = "menu")
    // Read only while drawing, so that opening the menu composes nothing on the way.
    val open = remember { { shown } }
    Box(modifier.fillMaxSize()) {
        Shade(open)
        Column(Modifier.fillMaxHeight().padding(start = START, top = 30.dp, bottom = 30.dp).selectableGroup()) {
            SignIn(open)
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TvPlace.entries.filter { it != TvPlace.SETTINGS }.forEach { Item(it, model, open) }
            }
            Spacer(Modifier.weight(1f))
            Item(TvPlace.SETTINGS, model, open)
        }
    }
}

/**
 * The picture at the top of the menu, which becomes a button while the menu is open. Unlike the rows under it, it keeps
 * its colours with the focus and gets a line around it.
 */
@Composable
internal fun SignIn(
    open: () -> Float,
    modifier: Modifier = Modifier,
    focused: () -> Boolean = { false },
) {
    val label = stringResource(R.string.tv_sign_in)
    val colors = Tokens.color
    Line(
        label,
        open,
        colors.text,
        modifier
            .tvFocus(FocusLook.OUTLINE, CORNER, colors.text, line = ButtonLine, focused = focused)
            // Before what makes it pale, or the page would show through.
            .drawBehind { drawRoundRect(ButtonGround, alpha = open(), cornerRadius = CornerRadius(CORNER.toPx())) }
            .later(Feature.SIGN_IN)
            .semantics { contentDescription = label },
    ) {
        Box(
            Modifier.size(SIDE).drawBehind {
                drawCircle(
                    lerp(colors.surfaceHigh, PictureGround, open()),
                    radius = lerp(PICTURE, OPEN_PICTURE, open()).toPx() / 2,
                )
            },
            Alignment.Center,
        ) {
            RailIcon(
                CommonR.drawable.ic_person,
                PERSON,
                colors.text,
                Modifier.graphicsLayer {
                    scaleX = lerp(PERSON, OPEN_PERSON, open()) / PERSON
                    scaleY = scaleX
                },
            )
        }
    }
}

@Composable
private fun Item(
    place: TvPlace,
    model: TvModel,
    open: () -> Float,
) {
    val spot = TvSpot.Menu(place)
    val focused by model.rememberFocused(spot)
    val current = place == model.place
    val colors = Tokens.color
    val label = stringResource(place.label)
    val color =
        when {
            focused -> colors.onText
            current -> colors.text
            else -> colors.textQuiet
        }
    Line(
        label,
        open,
        color,
        Modifier
            .then(if (place.isReady) Modifier else Modifier.notYet())
            .tvSpot(spot, model, chosen = current)
            .semantics { contentDescription = label }
            .tvFocus(FocusLook.FILL, CORNER, colors.text) { focused },
    ) {
        val box = if (current && !focused) colors.surfaceHigh else Color.Transparent
        Box(Modifier.size(SIDE).background(box, RoundedCornerShape(CORNER)), Alignment.Center) {
            RailIcon(place.icon, 22.dp, color)
        }
    }
}

@Composable
private fun RailIcon(
    @DrawableRes icon: Int,
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Icon(painterResource(icon), contentDescription = null, modifier = modifier.size(size), tint = tint)
}

/** An icon of the menu, and beside it its name while the menu is open. */
@Composable
private fun Line(
    label: String,
    open: () -> Float,
    color: Color,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val hasName by remember(open) { derivedStateOf { open() > 0f } }
    Row(
        // No wider than what is drawn: for a screen reader the rest would cover the cards beside it.
        modifier.width(if (hasName) OPEN_WIDTH else SIDE).height(SIDE),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon()
        if (hasName) {
            Text(
                label,
                Modifier.graphicsLayer { alpha = open() },
                color = color,
                style = TextTokens.Tv.menu,
                maxLines = 1,
            )
        }
    }
}

/** Lies over the page while the menu is open: solid behind the menu, thinner to the right. */
@Suppress("MagicNumber")
@Composable
private fun Shade(open: () -> Float) {
    val background = Tokens.color.background
    val shade =
        remember(background) {
            Brush.horizontalGradient(
                0f to background,
                0.26f to background.copy(alpha = 0.97f),
                0.6f to background.copy(alpha = 0.45f),
                1f to background.copy(alpha = 0.45f),
            )
        }
    Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = open() }.background(shade))
}
