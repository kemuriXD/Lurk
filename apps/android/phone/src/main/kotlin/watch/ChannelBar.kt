package io.github.kemurixd.lurk.android.phone.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.kemurixd.lurk.android.common.ui.LiveDot
import io.github.kemurixd.lurk.android.common.ui.PlatformBadge
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.common.formatViewers
import io.github.kemurixd.lurk.feature.common.spokenViewers
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Who is on, under the picture. Viewers are left out once the stream isn't [live]. */
@Composable
internal fun ChannelBar(
    stream: Stream,
    live: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .semantics { isTraversalGroup = true },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(stream.avatarUrl)
        ChannelText(stream, live, gap = 5.dp, Modifier.weight(1f))
        Follow()
    }
}

/**
 * The name with its service and viewers, and the title under it, on the page or [onVideo]. A screen reader hears it as
 * one sentence.
 */
@Composable
internal fun ChannelText(
    stream: Stream,
    live: Boolean,
    gap: Dp,
    modifier: Modifier = Modifier,
    onVideo: Boolean = false,
) {
    val colors = if (onVideo) Tokens.dark else Tokens.color
    val said =
        listOfNotNull(
            stream.displayName,
            stream.channel.platform.label,
            if (live) spokenViewers(stream.viewers) else null,
            stream.title,
        ).filter { it.isNotBlank() }.joinToString()
    Column(
        modifier.clearAndSetSemantics { contentDescription = said },
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stream.displayName,
                Modifier.weight(1f, fill = false),
                color = colors.text,
                style = TextTokens.Phone.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
            PlatformBadge(stream.channel.platform, size = 15.dp)
            if (live) {
                // The dot's ring reaches into the gaps on both sides of it.
                Spacer(Modifier.width(6.5.dp))
                LiveDot(live = true, moving = true)
                Spacer(Modifier.width(4.5.dp))
                Text(
                    formatViewers(stream.viewers),
                    color = colors.textQuiet,
                    style = TextTokens.Phone.number,
                    maxLines = 1,
                )
            }
        }
        Text(
            stream.title,
            color = if (onVideo) colors.onVideoQuiet else colors.textQuiet,
            style = TextTokens.Phone.detail,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Avatar(url: String?) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Tokens.color.surface),
        contentAlignment = Alignment.Center,
    ) {
        if (url == null) {
            Icon(painterResource(CommonR.drawable.ic_person), null, Modifier.size(22.dp), Tokens.color.textQuiet)
        } else {
            AsyncImage(url, contentDescription = null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun Follow() {
    val said = stringResource(R.string.follow)
    Box(
        Modifier
            .size(52.dp, 48.dp)
            .later(Feature.FOLLOW)
            .clip(RoundedCornerShape(24.dp))
            .background(Tokens.color.surface)
            .clickable(role = Role.Button) {}
            .semantics { contentDescription = said },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(CommonR.drawable.ic_heart), null, Modifier.size(20.dp), Tokens.color.text)
    }
}
