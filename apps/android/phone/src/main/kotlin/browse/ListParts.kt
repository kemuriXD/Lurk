package io.github.kemurixd.lurk.android.phone.browse

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.PageButton
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.logo
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import kotlin.math.roundToInt
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** The two halves of Browse. Categories has no page yet. It stays at the top while the list scrolls. */
@Composable
internal fun PageTabs(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(Tokens.color.background).padding(start = 20.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        PageTab(stringResource(R.string.page_categories), selected = false, Modifier.later(Feature.CATEGORIES))
        PageTab(stringResource(R.string.page_live), selected = true)
    }
}

@Composable
private fun PageTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = Tokens.color
    Column(
        modifier
            .selectable(selected, enabled = selected, role = Role.Tab, onClick = {})
            .padding(top = 8.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            color = if (selected) colors.text else colors.textQuiet,
            style = if (selected) TextTokens.Phone.name else TextTokens.Phone.tab,
        )
        Box(
            Modifier
                .size(44.dp, 3.dp)
                .background(if (selected) colors.accent else Color.Transparent, RoundedCornerShape(2.dp)),
        )
    }
}

/** The room that opens above the list while it is pulled and while the new list is on its way. */
@Composable
internal fun Refreshing(
    shown: () -> Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            // Outside the change of height, so that the spinner stays within the room that has opened.
            .clipToBounds()
            // Read while laying out, so that a pull doesn't compose the list again for every pixel.
            .layout { measurable, constraints ->
                val whole = measurable.measure(constraints)
                val height = (whole.height * shown().coerceIn(0f, 1f)).roundToInt()
                layout(whole.width, height) { whole.place(0, height - whole.height) }
            }.height(50.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Spinner(Modifier.padding(top = 3.dp).size(21.dp))
    }
}

/** Three quarters of a ring, going round, as drawn. It stands still where the device asks for less motion. */
@Composable
private fun Spinner(modifier: Modifier = Modifier) {
    val turn by
        rememberInfiniteTransition("spinner").animateFloat(
            initialValue = 0f,
            targetValue = FULL_TURN,
            animationSpec = infiniteRepeatable(tween(TURN_MILLIS, easing = LinearEasing)),
            label = "turn",
        )
    val color = Tokens.color.accent
    Canvas(modifier.progressSemantics()) {
        // Read while drawing, so that turning composes nothing.
        rotate(turn) {
            drawArc(
                color,
                startAngle = 0f,
                sweepAngle = ARC,
                useCenter = false,
                style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

/** Says that one service's half of the list is missing, with a way to ask again. */
@Composable
internal fun Notice(
    platform: Platform,
    onRetry: (Platform) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .padding(start = SpaceTokens.Phone.margin, end = SpaceTokens.Phone.margin, bottom = 20.dp)
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .background(Tokens.color.surface, RoundedCornerShape(14.dp))
            .padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(CommonR.drawable.ic_alert),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = Tokens.color.textQuiet,
        )
        Text(
            stringResource(R.string.not_responding, platform.label),
            Modifier.weight(1f),
            color = Tokens.color.text,
            style = TextTokens.Phone.number,
        )
        PageButton(
            stringResource(R.string.retry),
            onClick = { onRetry(platform) },
            modifier = Modifier.height(48.dp),
            container = Tokens.color.surfaceHigh,
            content = Tokens.color.text,
        )
    }
}

/** The button that leads from a quiet service to the other one. */
@Composable
internal fun WatchInstead(
    platform: Platform,
    onSelectFilter: (PlatformFilter) -> Unit,
) {
    PageButton(
        stringResource(R.string.watch_instead, platform.label),
        onClick = {
            onSelectFilter(platform.filter)
        },
        icon = platform.logo,
        iconTint = if (platform == Platform.TWITCH) Tokens.color.twitch else Tokens.color.onText,
    )
}

private const val FULL_TURN = 360f
private const val ARC = 270f
private const val TURN_MILLIS = 900

/** The widths of a waiting row's three bars, so that the rows don't look stamped. */
private val BarWidths =
    listOf(
        Triple(120.dp, 200.dp, 80.dp),
        Triple(108.dp, 188.dp, 68.dp),
        Triple(96.dp, 176.dp, 56.dp),
    )

/** A row before anything is there. It stands still. */
@Composable
internal fun SkeletonRow(
    index: Int,
    modifier: Modifier = Modifier,
) {
    val colors = Tokens.color
    val (first, second, third) = BarWidths[index % BarWidths.size]
    Row(modifier.height(SpaceTokens.Phone.rowHeight)) {
        Box(
            Modifier
                .size(SpaceTokens.Phone.pictureWidth, SpaceTokens.Phone.pictureHeight)
                .background(colors.surface, RoundedCornerShape(SpaceTokens.Phone.pictureCorner)),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.padding(top = 11.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Bar(first, 12.dp, colors.surfaceHigh)
            Bar(second, 10.dp, colors.surface)
            Bar(third, 10.dp, colors.surface)
        }
    }
}

@Composable
private fun Bar(
    width: Dp,
    height: Dp,
    color: Color,
) {
    Box(Modifier.size(width, height).background(color, CircleShape))
}

/** The filter that shows this service alone. */
internal val Platform.filter: PlatformFilter
    get() =
        when (this) {
            Platform.TWITCH -> PlatformFilter.TWITCH
            Platform.KICK -> PlatformFilter.KICK
        }
