package io.github.kemurixd.lurk.android.phone.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.LiveDot
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.formatRunningTime
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import kotlinx.coroutines.delay
import kotlin.time.Instant

private const val SECOND_MILLIS = 1_000L

/** The dot, how long the stream has run, and the way back to live when the picture isn't. */
@Composable
internal fun LiveTime(
    stream: Stream,
    state: WatchUiState,
    onIntent: (WatchIntent) -> Unit,
    style: TextStyle,
    now: () -> Instant,
    modifier: Modifier = Modifier,
) {
    val said = stringResource(if (state.live) R.string.live else R.string.behind_live)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.semantics(mergeDescendants = true) { stateDescription = said },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveDot(live = state.live, moving = state.live, size = 20.dp, ring = state.live)
            Spacer(Modifier.width(7.dp))
            stream.startedAt?.let { RunningTime(it, style, now) }
        }
        if (state.backToLive) {
            Spacer(Modifier.width(12.dp))
            BackToLive { onIntent(WatchIntent.BackToLive) }
        }
    }
}

/** Counts on by itself, so that a new second draws nothing but these figures again. */
@Composable
private fun RunningTime(
    startedAt: Instant,
    style: TextStyle,
    now: () -> Instant,
) {
    val clock by rememberUpdatedState(now)
    val started = startedAt.toEpochMilliseconds()
    val text by produceState(formatRunningTime(started, clock().toEpochMilliseconds()), started) {
        while (true) {
            val at = clock().toEpochMilliseconds()
            value = formatRunningTime(started, at)
            delay(SECOND_MILLIS - (at - started).mod(SECOND_MILLIS))
        }
    }
    // Figures of one width, or everything after them would move each second.
    Text(text, color = Tokens.color.onVideo, style = style.copy(fontFeatureSettings = "tnum"), maxLines = 1)
}

private const val PILL_ALPHA = 0.18f

@Composable
private fun BackToLive(onClick: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = 28.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = PILL_ALPHA))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_go_live), contentDescription = null, Modifier.size(16.dp), Color.White)
        Text(
            stringResource(R.string.back_to_live),
            color = Color.White,
            style = TextTokens.Phone.number.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}
