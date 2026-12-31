package io.github.kemurixd.lurk.android.phone.watch

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kemurixd.lurk.android.common.ui.Press
import io.github.kemurixd.lurk.android.common.ui.Spinner
import io.github.kemurixd.lurk.android.common.ui.capTrim
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.pressed
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchView
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/**
 * What there is to say while there is no picture, in the middle of a picture that is dimmed by [dim]. The [gap]s are
 * all the same, measured from the letters.
 */
@Composable
internal fun VideoMessage(
    view: WatchView,
    platform: Platform,
    onIntent: (WatchIntent) -> Unit,
    gap: Dp,
    dim: Float,
) {
    val colors = Tokens.color
    Box(
        Modifier.fillMaxSize().background(colors.background.copy(alpha = dim)).semantics {
            isTraversalGroup = true
            traversalIndex = MIDDLE
        },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (view) {
                WatchView.RECONNECTING -> {
                    VideoSpinner()
                    Line(stringResource(CommonR.string.reconnecting), TextTokens.Phone.name)
                    Pill(
                        CommonR.string.reload,
                        colors.surfaceHigh,
                        colors.text,
                        height = 36.dp,
                        onClick = { onIntent(WatchIntent.Reload) },
                    )
                }

                WatchView.WONT_PLAY -> {
                    Line(stringResource(CommonR.string.wont_play), TextTokens.Phone.sheet)
                    Line(
                        stringResource(CommonR.string.no_picture, platform.label),
                        TextTokens.Phone.detail.copy(fontSize = 13.sp),
                        colors.textQuiet,
                    )
                    Pill(
                        CommonR.string.try_again,
                        colors.text,
                        colors.onText,
                        height = 38.dp,
                        onClick = { onIntent(WatchIntent.TryAgain) },
                    )
                }

                WatchView.ENDED -> {
                    Line(stringResource(CommonR.string.ended), TextTokens.Phone.sheet)
                    Pill(
                        CommonR.string.go_to_channel,
                        colors.text,
                        colors.onText,
                        height = 38.dp,
                        onClick = {},
                        modifier = Modifier.later(Feature.CHANNEL_PAGE),
                    )
                }

                else -> {
                    VideoSpinner()
                }
            }
        }
    }
}

@Composable
internal fun VideoSpinner(modifier: Modifier = Modifier) {
    val said = stringResource(CommonR.string.loading)
    Spinner(
        modifier
            .semantics {
                contentDescription = said
                traversalIndex = -1f
            }.size(34.dp)
            .padding(4.25.dp),
        stroke = 2.2.dp,
    )
}

@Composable
private fun Line(
    text: String,
    style: TextStyle,
    color: Color = Tokens.color.onVideo,
) = Text(
    text,
    // Nobody presses anything for these to appear, so they are read out by themselves.
    Modifier.semantics { liveRegion = LiveRegionMode.Polite }.capTrim(style.fontSize),
    color = color,
    style = style,
    textAlign = TextAlign.Center,
)

@Composable
private fun Pill(
    label: Int,
    container: Color,
    content: Color,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presses = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressed(presses, Press.BUTTON)
            .heightIn(min = height)
            .clip(CircleShape)
            .background(container)
            .clickable(presses, LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(label), color = content, style = TextTokens.Phone.button, textAlign = TextAlign.Center)
    }
}
