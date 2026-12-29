package io.github.kemurixd.lurk.android.tv.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.Avatar
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.key

internal const val TILE_ON_MESSAGE = 0.14f

/** Other channels to switch to, in a row at the bottom. */
@Composable
internal fun SwitchTiles(
    remote: WatchRemote,
    modifier: Modifier = Modifier,
) {
    val state = remote.state
    Box(modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.tv_switch_to),
            Modifier
                .offset(48.dp, 423.dp)
                .height(21.dp)
                .wrapContentHeight()
                .semantics { heading() },
            color = Tokens.color.onVideo,
            style = TextTokens.Tv.button,
            maxLines = 1,
        )
        Row(Modifier.offset(48.dp, 454.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.switchTo.isEmpty()) TvVideoSpinner(Modifier.padding(vertical = 4.dp))
            state.switchTo.forEach { stream ->
                key(stream.key) {
                    val spot = WatchSpot.Tile(stream.key)
                    SwitchTile(
                        stream,
                        focused = remote.focused == spot,
                        fill = OnPicture.copy(alpha = if (state.view.isOver) TILE_ON_MESSAGE else BUTTON_ON_PICTURE),
                        Modifier.watchSpot(spot, remote),
                    )
                }
            }
        }
    }
}

private val Category = Color(0xFFD0D4DA)
private val CategoryFocused = Color(0xFF4A4E56)

@Composable
private fun SwitchTile(
    stream: Stream,
    focused: Boolean,
    fill: Color,
    modifier: Modifier = Modifier,
) {
    val colors = Tokens.color
    Row(
        modifier
            .size(207.dp, 56.dp)
            .background(if (focused) colors.text else fill, RoundedCornerShape(14.dp))
            .padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Avatar(stream.avatarUrl, stream.channel, 40.dp)
        Column {
            Text(
                stream.displayName,
                color = if (focused) colors.onText else colors.onVideo,
                style = TextTokens.Tv.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            stream.category?.name?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    color = if (focused) CategoryFocused else Category,
                    style = TextTokens.Tv.detail,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
