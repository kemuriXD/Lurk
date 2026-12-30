package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.images.Preview
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.formatRunningTimeShort
import io.github.kemurixd.lurk.feature.common.formatViewers
import kotlin.time.Instant

/**
 * One live channel of a TV list: its picture with the viewers and the running time on it, and under it whose it is and
 * what is on. Everything stands where it is drawn, whatever the names are. A screen reader hears one sentence.
 *
 * The card that is [focused] is a little larger than the others, with a line around it. Only its layers change on the
 * way there, so nothing is composed or drawn anew. [now] is the time in milliseconds; as a state it may change every
 * minute. The picture can be found among [LocalPlaces] by the name of its [place].
 */
@Composable
fun TvCard(
    stream: Stream,
    focused: () -> Boolean,
    now: () -> Long,
    modifier: Modifier = Modifier,
    place: String? = null,
) {
    val said = remember(stream) { stream.spoken }
    val lift = rememberLift(focused)
    val space = SpaceTokens.Tv
    Column(
        modifier.width(space.pictureWidth).semantics(mergeDescendants = true) { contentDescription = said },
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Picture(stream, lift, now, place)
        Row(
            // The names keep their size and go with the edges of the picture.
            Modifier
                .graphicsLayer {
                    val out = (lift.scale - 1f) / 2
                    translationX = -out * space.pictureWidth.toPx()
                    translationY = out * space.pictureHeight.toPx()
                }.height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Avatar(stream.avatarUrl, stream.channel, size = 34.dp)
            About(stream)
        }
    }
}

@Composable
private fun Picture(
    stream: Stream,
    lift: Lift,
    now: () -> Long,
    place: String?,
) {
    val space = SpaceTokens.Tv
    Box(
        Modifier
            .graphicsLayer {
                scaleX = lift.scale
                scaleY = lift.scale
            }.placed(LocalPlaces.current, place)
            .testTag(TvCardTags.PICTURE)
            .size(space.pictureWidth, space.pictureHeight),
    ) {
        PictureItself(stream, now)
        Outline(lift, Modifier.matchParentSize())
    }
}

/** How much brighter the chosen picture is where nothing may grow. */
private const val LIGHT = 0.08f

@Composable
private fun Outline(
    lift: Lift,
    modifier: Modifier = Modifier,
) {
    val corner = SpaceTokens.Tv.pictureCorner
    Spacer(
        modifier
            .graphicsLayer {
                alpha = lift.line
                // The line lies outside of this. A layer that is blended as a whole would cut it off.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }.drawBehind {
                if (lift.isStill) drawRoundRect(Color.White, alpha = LIGHT, cornerRadius = CornerRadius(corner.toPx()))
            }.tvFocus(FocusLook.OUTLINE, corner) { true },
    )
}

@Composable
private fun PictureItself(
    stream: Stream,
    now: () -> Long,
) {
    val space = SpaceTokens.Tv
    Box(
        Modifier
            .fillMaxSize()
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
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(7.dp)) {
            Label(Modifier.testTag(TvCardTags.VIEWERS)) {
                // The dot is half as wide as the whole, which is made for a ring around it.
                LiveDot(
                    live = true,
                    moving = true,
                    Modifier.width(7.dp).wrapContentWidth(unbounded = true),
                    size = 14.dp,
                )
                Spacer(Modifier.width(8.dp))
                Number(formatViewers(stream.viewers))
            }
            Spacer(Modifier.weight(1f))
            stream.startedAt?.let { start -> Label(Modifier.testTag(TvCardTags.TIME)) { RunningTime(start, now) } }
        }
    }
}

/** A number on a picture, on a dark label of its own. */
@Composable
private fun Label(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier
            .height(21.dp)
            .background(Tokens.color.videoLabel, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun RunningTime(
    start: Instant,
    now: () -> Long,
) {
    val time by remember(start, now) { derivedStateOf { formatRunningTimeShort(start.toEpochMilliseconds(), now()) } }
    Number(time)
}

@Composable
private fun Number(text: String) {
    Text(text, color = Tokens.color.onVideo, style = TextTokens.Tv.number, maxLines = 1)
}

@Composable
private fun About(stream: Stream) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.testTag(TvCardTags.NAME).line(19.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                stream.displayName,
                Modifier.weight(1f, fill = false),
                color = Tokens.color.text,
                style = TextTokens.Tv.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            PlatformBadge(stream.channel.platform)
        }
        Text(
            stream.category?.name.orEmpty(),
            Modifier.testTag(TvCardTags.CATEGORY).line(17.dp),
            color = Tokens.color.textQuiet,
            style = TextTokens.Tv.detail,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Takes exactly this much height. Scripts that come from the system's fonts are taller than Geist and would otherwise
 * push the card apart; they reach a little beyond their line instead.
 */
private fun Modifier.line(height: Dp): Modifier = height(height).wrapContentHeight(unbounded = true)
