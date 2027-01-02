package io.github.kemurixd.lurk.android.tv.watch

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.PlayPauseIcon
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.player.WatchView
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** What a button and a tile are filled with, very thinly, while they don't have the focus. */
internal val OnPicture = Color.White
internal const val BUTTON_ON_PICTURE = 0.16f

/** The buttons under the picture. The one with the focus is white and shows its name. */
@Composable
internal fun TvControls(
    remote: WatchRemote,
    hasChat: Boolean,
    onChatSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = stringResource(CommonR.string.chat_settings)
    val paused = remote.state.view == WatchView.PAUSED
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TvButton(
            icon = { PlayPause(playing = !paused, it) },
            title = stringResource(if (paused) CommonR.string.play else CommonR.string.pause),
            focused = remote.isLit(WatchSpot.PlayPause),
            Modifier.watchSpot(WatchSpot.PlayPause, remote),
        )
        if (remote.state.backToLive) {
            // Its icon alone says too little, so its name is always there.
            TvButton(
                CommonR.drawable.ic_go_live,
                stringResource(CommonR.string.back_to_live),
                focused = remote.isLit(WatchSpot.BackToLive),
                Modifier.watchSpot(WatchSpot.BackToLive, remote),
                named = true,
                iconSize = 18.dp,
            )
        }
        NotReady(R.drawable.tv_heart, stringResource(CommonR.string.follow), Feature.FOLLOW)
        TvButton(
            R.drawable.tv_chat,
            stringResource(if (hasChat) CommonR.string.chat_hide else CommonR.string.chat_show),
            focused = remote.isLit(WatchSpot.Chat),
            Modifier.watchSpot(WatchSpot.Chat, remote).semantics {
                if (hasChat) {
                    onLongClick(settings) {
                        onChatSettings()
                        true
                    }
                }
            },
        )
        NotReady(R.drawable.tv_sliders, stringResource(CommonR.string.player_settings), Feature.PLAYER_MENU)
        TvButton(
            R.drawable.tv_switch,
            stringResource(R.string.tv_switch_stream),
            focused = remote.isLit(WatchSpot.Switch),
            Modifier.watchSpot(WatchSpot.Switch, remote),
        )
    }
}

@Composable
private fun NotReady(
    @DrawableRes icon: Int,
    title: String,
    feature: Feature,
) = TvButton(icon, title, focused = false, Modifier.later(feature))

/** Drawn a little larger than the other icons, in the same room. */
@Composable
private fun PlayPause(
    playing: Boolean,
    color: Color,
) = Box(Modifier.size(ICON), contentAlignment = Alignment.Center) {
    PlayPauseIcon(playing, PLAY_PAUSE, color, Modifier.requiredSize(PLAY_PAUSE))
}

private val PLAY_PAUSE = 36.dp
private val HEIGHT = 48.dp
private val ICON = 24.dp

@Composable
private fun TvButton(
    @DrawableRes icon: Int,
    title: String,
    focused: Boolean,
    modifier: Modifier = Modifier,
    named: Boolean = focused,
    iconSize: Dp = ICON,
) = TvButton(
    icon = { Icon(painterResource(icon), contentDescription = null, Modifier.size(iconSize), tint = it) },
    title,
    focused,
    modifier,
    named,
    iconSize,
)

/** The [icon] is given its colour. */
@Composable
private fun TvButton(
    icon: @Composable (Color) -> Unit,
    title: String,
    focused: Boolean,
    modifier: Modifier = Modifier,
    named: Boolean = focused,
    iconSize: Dp = ICON,
) {
    val colors = Tokens.color
    val color = if (focused) colors.onText else colors.onVideo
    Row(
        modifier
            .semantics { if (!named) contentDescription = title }
            .height(HEIGHT)
            .background(if (focused) colors.text else OnPicture.copy(alpha = BUTTON_ON_PICTURE), CircleShape)
            .padding(horizontal = if (named) 18.dp else (HEIGHT - iconSize) / 2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (iconSize < ICON) 6.dp else 8.dp),
    ) {
        icon(color)
        if (named) Text(title, color = color, style = TextTokens.Tv.button, maxLines = 1)
    }
}
