package io.github.kemurixd.lurk.android.tv.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kemurixd.lurk.android.common.ui.capTrim
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.TvPill
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.player.WatchView
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val DIM_WAITING = 0.7f
private const val DIM_OVER = 0.88f

/** What there is to say while there is no picture, in the middle of a dimmed screen, and other channels below it. */
@Composable
internal fun BoxScope.TvWatchMessage(
    platform: Platform,
    remote: WatchRemote,
) {
    val view = remote.state.view
    val dim = Tokens.color.background.copy(alpha = if (view.isOver) DIM_OVER else DIM_WAITING)
    Column(
        Modifier.fillMaxSize().background(dim),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (view) {
            WatchView.RECONNECTING -> {
                TvVideoSpinner()
                Line(stringResource(CommonR.string.reconnecting), TextTokens.Tv.message.copy(fontSize = 24.sp))
                Answer(stringResource(CommonR.string.reload), remote)
            }

            WatchView.WONT_PLAY -> {
                Line(stringResource(CommonR.string.wont_play), TextTokens.Tv.videoMessage)
                val text = stringResource(CommonR.string.no_picture, platform.label)
                Line(text, TextTokens.Tv.body, Tokens.color.textQuiet)
                Answer(stringResource(CommonR.string.try_again), remote)
            }

            WatchView.ENDED -> {
                Line(stringResource(CommonR.string.ended), TextTokens.Tv.videoMessage)
                TvPill(
                    stringResource(CommonR.string.go_to_channel),
                    focused = false,
                    Modifier.later(Feature.CHANNEL_PAGE),
                    ground = OnPicture.copy(alpha = TILE_ON_MESSAGE),
                )
            }

            else -> {
                TvVideoSpinner()
            }
        }
    }
    if (view.isOver && remote.state.switchTo.isNotEmpty()) SwitchTiles(remote)
}

@Composable
private fun Answer(
    title: String,
    remote: WatchRemote,
) = TvPill(
    title,
    focused = remote.focused == WatchSpot.Answer,
    Modifier.watchSpot(WatchSpot.Answer, remote),
    ground = OnPicture.copy(alpha = TILE_ON_MESSAGE),
)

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
    maxLines = 1,
)
