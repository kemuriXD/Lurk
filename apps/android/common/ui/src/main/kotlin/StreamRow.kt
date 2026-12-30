package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.images.Preview
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.formatViewers
import io.github.kemurixd.lurk.feature.common.key

/**
 * One live channel in a list: its picture, then name, title, viewers and category on one line each. The row is as high
 * as the picture and grows only when the text is set larger. A screen reader hears it as one sentence. Its
 * picture can be found among [LocalPlaces] by the channel's key. [presses] tells of a finger on it.
 */
@Composable
fun StreamRow(
    stream: Stream,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    presses: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val said = remember(stream) { stream.spoken }
    val space = SpaceTokens.Phone
    Row(
        modifier
            .pressed(presses, Press.CARD)
            .heightIn(min = space.rowHeight)
            .clickable(presses, LocalIndication.current, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = said },
    ) {
        Box(
            Modifier
                .placed(LocalPlaces.current, stream.key)
                .testTag(StreamRowTags.PICTURE)
                .size(space.pictureWidth, space.pictureHeight)
                .clip(RoundedCornerShape(space.pictureCorner))
                .background(Tokens.color.surface),
        ) {
            stream.thumbnailUrl?.let {
                Preview(
                    it,
                    stream.channel,
                    Modifier.matchParentSize(),
                    ContentScale.Crop,
                    fadesIn = true,
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            NameLine(stream)
            OneLine(stream.title, Modifier.testTag(StreamRowTags.TITLE).lineOf(TextTokens.Phone.detail))
            DetailLine(stream)
        }
    }
}

/**
 * Takes exactly one line of [style] in the row. Scripts that come from the system's fonts, such as Arabic, are taller
 * than Geist and would otherwise push the row apart; they reach a little beyond their line instead.
 */
@Composable
private fun Modifier.lineOf(style: TextStyle): Modifier {
    val height = with(LocalDensity.current) { (style.fontSize * style.lineHeight.value).toDp() }
    return height(height).wrapContentHeight(unbounded = true)
}

@Composable
private fun NameLine(stream: Stream) {
    Row(
        Modifier.testTag(StreamRowTags.NAME).lineOf(TextTokens.Phone.name),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stream.displayName,
            Modifier.weight(1f, fill = false),
            color = Tokens.color.text,
            style = TextTokens.Phone.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        PlatformBadge(stream.channel.platform)
    }
}

@Composable
private fun DetailLine(stream: Stream) {
    val quiet = Tokens.color.textQuiet
    Row(
        Modifier.testTag(StreamRowTags.DETAILS).lineOf(TextTokens.Phone.detail),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveDot(live = true, moving = true)
        Spacer(Modifier.width(8.dp))
        Text(formatViewers(stream.viewers), color = quiet, style = TextTokens.Phone.number, maxLines = 1)
        stream.category?.let {
            Text("·", Modifier.padding(horizontal = 7.dp), color = quiet, style = TextTokens.Phone.detail)
            OneLine(it.name, Modifier.weight(1f, fill = false), quiet = true)
        }
    }
}

@Composable
private fun OneLine(
    text: String,
    modifier: Modifier = Modifier,
    quiet: Boolean = false,
) {
    Text(
        text,
        modifier,
        color = if (quiet) Tokens.color.textQuiet else Tokens.color.text,
        style = TextTokens.Phone.detail,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
