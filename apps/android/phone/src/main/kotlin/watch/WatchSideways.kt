package io.github.kemurixd.lurk.android.phone.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kemurixd.lurk.android.common.ui.CONTROLS_IN
import io.github.kemurixd.lurk.android.common.ui.CONTROLS_OUT
import io.github.kemurixd.lurk.android.common.ui.Fading
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Room at the sides for the controls, and more where the camera needs it. */
private val SIDE = 44.dp

/** The middle as well: a white picture would leave nothing to see of the button there. */
private val Shade =
    Brush.verticalGradient(
        0f to black(0.72f),
        0.3f to black(0.48f),
        0.6f to black(0.48f),
        0.74f to black(0.55f),
        0.88f to black(0.66f),
        1f to black(0.74f),
    )
private val TopShade = Brush.verticalGradient(0f to black(0.88f), 0.4f to black(0.7f), 1f to Color.Transparent)

private const val DIM_WAITING = 0.66f
private const val DIM_OVER = 0.82f

/** What lies over the picture once it has the whole screen. The places for chat stay empty until there is one. */
@Composable
internal fun BoxScope.SidewaysPicture(
    stream: Stream,
    state: WatchUiState,
    onIntent: (WatchIntent) -> Unit,
    onTurn: () -> Unit,
    now: () -> Instant,
) {
    val view = state.view
    if (view.hasControls) {
        Buffering(state)
        Fading(state.controls, CONTROLS_IN, CONTROLS_OUT, Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Shade)) {
                DarkTop()
                PlayPause(state, onIntent, size = 76.dp, Modifier.align(Alignment.Center))
                SidewaysRows(stream, state, onIntent, onTurn, now)
            }
        }
    } else {
        val waiting = view == WatchView.STARTING || view == WatchView.RECONNECTING
        VideoMessage(
            view,
            stream.channel.platform,
            onIntent,
            gap = 20.dp,
            dim = if (waiting) DIM_WAITING else DIM_OVER,
        )
        if (waiting) DarkTop()
        SidewaysRows(stream, state, onIntent, onTurn, now)
    }
}

@Composable
private fun DarkTop() = Box(Modifier.fillMaxWidth().height(110.dp).background(TopShade))

@Composable
private fun BoxScope.SidewaysRows(
    stream: Stream,
    state: WatchUiState,
    onIntent: (WatchIntent) -> Unit,
    onTurn: () -> Unit,
    now: () -> Instant,
) {
    val sides =
        Modifier.windowInsetsPadding(
            WindowInsets.displayCutout
                .union(
                    WindowInsets(left = SIDE, right = SIDE),
                ).only(WindowInsetsSides.Horizontal),
        )
    Row(
        sides.align(Alignment.TopCenter).padding(top = 14.dp).fillMaxWidth().semantics {
            isTraversalGroup = true
            traversalIndex = TOP
        },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CloseButton(onIntent, Modifier.padding(top = 8.dp))
        Box(Modifier.weight(1f)) {
            ChannelText(stream, live = true, gap = 2.dp, Modifier.widthIn(max = 380.dp), onVideo = true)
        }
        PlayerButtons(Modifier.padding(top = 6.dp))
    }
    BottomRow(sides.align(Alignment.BottomCenter).padding(bottom = 24.dp)) {
        // Nothing runs before the first picture or after the end.
        if (state.view.hasControls || state.view == WatchView.RECONNECTING) {
            LiveTime(stream, state, onIntent, TextTokens.Phone.number.copy(fontSize = 15.sp), now)
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            VideoButton(R.drawable.ic_chat, CommonR.string.chat, later = Feature.CHAT)
            VideoButton(R.drawable.ic_fullscreen_exit, R.string.full_screen_exit, onClick = onTurn)
        }
    }
}
