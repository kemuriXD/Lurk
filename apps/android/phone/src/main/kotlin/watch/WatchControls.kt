package io.github.kemurixd.lurk.android.phone.watch

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.CONTROLS_IN
import io.github.kemurixd.lurk.android.common.ui.CONTROLS_OUT
import io.github.kemurixd.lurk.android.common.ui.Fading
import io.github.kemurixd.lurk.android.common.ui.PlayPauseIcon
import io.github.kemurixd.lurk.android.common.ui.Press
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.pressed
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Makes the controls readable on any picture, also a white one: darker towards the bottom, and at the very top. */
private val UprightShade =
    listOf(
        Brush.verticalGradient(
            0f to black(0.35f),
            0.5f to black(0.48f),
            0.66f to black(0.55f),
            0.83f to black(0.66f),
            1f to black(0.74f),
        ),
        Brush.verticalGradient(0f to black(0.72f), 0.4f to Color.Transparent),
    )

internal fun black(alpha: Float) = Color.Black.copy(alpha = alpha)

/** What lies over the picture of an upright phone. */
@Composable
internal fun UprightPicture(
    stream: Stream,
    state: WatchUiState,
    onIntent: (WatchIntent) -> Unit,
    onTurn: () -> Unit,
    now: () -> Instant,
) {
    if (!state.view.hasControls) {
        VideoMessage(state.view, stream.channel.platform, onIntent, gap = 16.dp, dim = uprightDim(state.view))
        TopRow(onIntent, Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
        return
    }
    Buffering(state)
    Fading(state.controls, CONTROLS_IN, CONTROLS_OUT, Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .background(UprightShade[0])
                .background(UprightShade[1])
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopRow(onIntent)
            PlayPause(state, onIntent, size = 64.dp)
            BottomRow {
                LiveTime(stream, state, onIntent, TextTokens.Phone.time, now)
                Spacer(Modifier.weight(1f))
                VideoButton(R.drawable.ic_fullscreen, R.string.full_screen, onClick = onTurn)
            }
        }
    }
}

/** Whether the view has the controls of a picture, rather than a message. */
internal val WatchView.hasControls: Boolean get() = this == WatchView.PLAYING || this == WatchView.PAUSED

private const val DIM_WAITING = 0.72f
private const val DIM_OVER = 0.9f

private fun uprightDim(view: WatchView): Float =
    if (view == WatchView.STARTING || view == WatchView.RECONNECTING) DIM_WAITING else DIM_OVER

/** The picture waits for more of the stream. The pause button has this place while the controls are up. */
@Composable
internal fun Buffering(state: WatchUiState) {
    if (state.buffering && !state.controls) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { VideoSpinner() }
    }
}

@Composable
private fun TopRow(
    onIntent: (WatchIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().semantics {
            isTraversalGroup = true
            traversalIndex = TOP
        },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        CloseButton(onIntent)
        PlayerButtons()
    }
}

// The order for a screen reader. By place alone the picture, which is behind all of them, would mix them up.
internal const val TOP = 1f
internal const val MIDDLE = 2f
internal const val BOTTOM = 3f

@Composable
internal fun BottomRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().semantics {
            isTraversalGroup = true
            traversalIndex = BOTTOM
        },
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun CloseButton(
    onIntent: (WatchIntent) -> Unit,
    modifier: Modifier = Modifier,
) = VideoButton(
    R.drawable.ic_down,
    R.string.close_stream,
    onClick = { onIntent(WatchIntent.Close) },
    modifier = modifier,
    size = 26.dp,
)

@Composable
internal fun PlayerButtons(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        VideoButton(R.drawable.ic_pip, R.string.picture_in_picture, later = Feature.PIP)
        VideoButton(CommonR.drawable.ic_sliders, CommonR.string.player_settings, later = Feature.PLAYER_MENU)
    }
}

@Composable
internal fun PlayPause(
    state: WatchUiState,
    onIntent: (WatchIntent) -> Unit,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val paused = state.view == WatchView.PAUSED
    VideoButton(
        if (paused) CommonR.string.play else CommonR.string.pause,
        onClick = { onIntent(WatchIntent.PlayPause) },
        modifier = modifier.semantics { traversalIndex = MIDDLE },
    ) { PlayPauseIcon(playing = !paused, size, Tokens.color.onVideo) }
}

/**
 * An icon on the picture. Only the icon takes room, as drawn; a finger may land up to 24 from its middle. With [later]
 * it is drawn for a page that doesn't exist yet.
 */
@Composable
internal fun VideoButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    size: Dp = 22.dp,
    later: Feature? = null,
) {
    VideoButton(label, onClick, modifier.then(later?.let { Modifier.later(it) } ?: Modifier)) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(size), tint = Tokens.color.onVideo)
    }
}

@Composable
private fun VideoButton(
    @StringRes label: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val presses = remember { MutableInteractionSource() }
    val said = stringResource(label)
    Box(
        modifier
            .pressed(presses, Press.BUTTON)
            .clickable(
                interactionSource = presses,
                indication = ripple(bounded = false, radius = 24.dp),
                role = Role.Button,
                onClick = onClick,
            ).semantics { contentDescription = said },
    ) { icon() }
}
