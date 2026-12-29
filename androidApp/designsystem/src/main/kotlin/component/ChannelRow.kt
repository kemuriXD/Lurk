package io.github.kemurixd.lurk.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.core.model.Channel
import io.github.kemurixd.lurk.designsystem.R
import io.github.kemurixd.lurk.designsystem.time.offlineStatus
import io.github.kemurixd.lurk.designsystem.time.rememberNow
import io.github.kemurixd.lurk.feature.common.formatViewers
import kotlin.time.Instant

private val RowPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 24.dp, bottom = 12.dp)

/**
 * One channel in a list (Figma ChannelRow). Shows the live dot and viewers while live, and a ring on the avatar
 * unless [showLiveRing] is off. The platform badge shows only while [showPlatform] is on. Offline, it says when the
 * channel was last live, counted from [now]; without one, it starts its own ticking clock. [now] is read only while
 * offline, so a tick never recomposes a live row.
 */
@Composable
fun ChannelRow(
    channel: Channel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLiveRing: Boolean = true,
    showPlatform: Boolean = true,
    now: (() -> Instant)? = null,
) {
    val live = channel.live
    val category = live?.category
    val supporting =
        when {
            live == null -> {
                offlineStatus(channel.lastStream?.startedAt, now?.invoke() ?: rememberNow())
            }

            category != null -> {
                stringResource(R.string.supporting_category_viewers, category.name, formatViewers(live.viewers))
            }

            else -> {
                stringResource(R.string.viewers_count, formatViewers(live.viewers))
            }
        }
    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(RowPadding),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LurkAvatar(channel.avatarUrl, channel.displayName, size = 40.dp, liveRing = live != null && showLiveRing)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = channel.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (showPlatform) PlatformBadge(channel.ref.platform)
            }
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (live != null) LiveDot()
    }
}
