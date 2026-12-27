package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import io.github.kemurixd.lurk.feature.common.formatRunningTime
import kotlinx.coroutines.delay
import kotlin.time.Instant

private const val SECOND_MILLIS = 1_000L

/** Counts on by itself, so that a new second draws nothing but these figures again. */
@Composable
fun RunningTime(
    startedAt: Instant,
    style: TextStyle,
    color: Color,
    now: () -> Instant,
    modifier: Modifier = Modifier,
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
    Text(text, modifier, color = color, style = style.copy(fontFeatureSettings = "tnum"), maxLines = 1)
}
