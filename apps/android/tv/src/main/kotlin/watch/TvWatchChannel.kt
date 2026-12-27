package io.github.kemurixd.lurk.android.tv.watch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kemurixd.lurk.android.common.ui.Avatar
import io.github.kemurixd.lurk.android.common.ui.LiveDot
import io.github.kemurixd.lurk.android.common.ui.PlatformBadge
import io.github.kemurixd.lurk.android.common.ui.RunningTime
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.formatViewers
import io.github.kemurixd.lurk.feature.common.spokenViewers
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private val TEXT_WIDTH = 420.dp

/** Who is on: the name with its service and viewers, and the title under it. It is read out as one sentence. */
@Composable
internal fun TvWatchChannel(
    stream: Stream,
    modifier: Modifier = Modifier,
) {
    val said =
        listOf(stream.displayName, stream.channel.platform.label, spokenViewers(stream.viewers), stream.title)
            .filter { it.isNotBlank() }
            .joinToString()
    Row(
        modifier.clearAndSetSemantics { contentDescription = said },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(stream.avatarUrl, stream.channel, 48.dp, Modifier.padding(top = 1.dp))
        Column(Modifier.widthIn(max = TEXT_WIDTH), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            NameAndViewers(stream)
            Text(
                stream.title,
                Modifier.height(20.dp).wrapContentHeight(unbounded = true),
                Tokens.color.onVideoQuiet,
                style = TextTokens.Tv.watchingTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NameAndViewers(stream: Stream) {
    Row(Modifier.height(27.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stream.displayName,
            Modifier.weight(1f, fill = false).wrapContentHeight(unbounded = true),
            Tokens.color.onVideo,
            style = TextTokens.Tv.watching,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(9.dp))
        PlatformBadge(stream.channel.platform, size = 15.dp)
        // The dot's ring reaches into the gaps on both sides of it.
        Spacer(Modifier.width(5.5.dp))
        LiveDot(live = true, moving = true)
        Spacer(Modifier.width(4.5.dp))
        Text(
            formatViewers(stream.viewers),
            color = Tokens.color.textQuiet,
            style = TextTokens.Tv.number.copy(fontSize = 14.sp),
            maxLines = 1,
        )
    }
}

/** How long the stream has run. The dot is grey once the picture isn't [live]. */
@Composable
internal fun TvWatchTime(
    stream: Stream,
    live: Boolean,
    now: () -> Instant,
    modifier: Modifier = Modifier,
) {
    val said = stringResource(if (live) CommonR.string.live else CommonR.string.behind_live)
    Row(
        modifier.height(22.dp).semantics(mergeDescendants = true) { stateDescription = said },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveDot(live = live, moving = live, size = 20.dp, ring = live)
        val started = stream.startedAt ?: return@Row
        Spacer(Modifier.width(7.dp))
        RunningTime(started, TextTokens.Tv.time, Tokens.color.onVideo, now)
    }
}
