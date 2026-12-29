package io.github.kemurixd.lurk.android.phone.browse

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.kemurixd.lurk.android.common.ui.PageButton
import io.github.kemurixd.lurk.android.common.ui.SLIDE_MILLIS
import io.github.kemurixd.lurk.android.common.ui.Spinner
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

private const val CATEGORIES = 0
private const val LIVE_CHANNELS = 1

/**
 * The two halves of Browse, with a line under the [selected] one that slides to it. Categories has no page yet. It
 * stays at the top while the list scrolls.
 */
@Composable
internal fun PageTabs(
    modifier: Modifier = Modifier,
    selected: Int = LIVE_CHANNELS,
) {
    val line = Tokens.color.accent
    val place = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) { place.animateTo(selected.toFloat(), tween(SLIDE_MILLIS)) }
    // The middle of each tab. They are as wide as their names.
    val middles = remember { mutableStateListOf(0f, 0f) }
    val measured = { tab: Int -> Modifier.onPlaced { middles[tab] = it.boundsInParent().center.x } }
    Row(
        modifier
            .fillMaxWidth()
            .background(Tokens.color.background)
            .padding(start = 20.dp, end = 16.dp)
            .drawBehind {
                drawRoundRect(
                    line,
                    topLeft =
                        Offset(
                            lerp(middles[CATEGORIES], middles[LIVE_CHANNELS], place.value) - LINE.width.toPx() / 2,
                            size.height - (UNDER_LINE + LINE.height).toPx(),
                        ),
                    size = LINE.toSize(),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            },
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        PageTab(
            stringResource(CommonR.string.page_categories),
            selected == CATEGORIES,
            measured(CATEGORIES).later(Feature.CATEGORIES),
        )
        PageTab(stringResource(CommonR.string.page_live), selected == LIVE_CHANNELS, measured(LIVE_CHANNELS))
    }
}

private val LINE = DpSize(44.dp, 3.dp)
private val UNDER_LINE = 20.dp

@Composable
private fun PageTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = Tokens.color
    Text(
        label,
        modifier
            .selectable(selected, enabled = selected, role = Role.Tab, onClick = {})
            // Below the name there are 8, the line and what is under it.
            .padding(top = 8.dp, bottom = 8.dp + LINE.height + UNDER_LINE),
        color = if (selected) colors.text else colors.textQuiet,
        style = if (selected) TextTokens.Phone.name else TextTokens.Phone.tab,
    )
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
            stringResource(CommonR.string.not_responding, platform.label),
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
        stringResource(CommonR.string.watch_instead, platform.label),
        onClick = {
            onSelectFilter(platform.filter)
        },
        icon = platform.logo,
        iconTint = if (platform == Platform.TWITCH) Tokens.color.twitch else Tokens.color.onText,
    )
}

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
