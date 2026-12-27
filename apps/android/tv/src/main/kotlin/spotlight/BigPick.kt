package io.github.kemurixd.lurk.android.tv.spotlight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.android.tv.TvModel
import io.github.kemurixd.lurk.android.tv.TvPill
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.rememberFocused
import io.github.kemurixd.lurk.android.tv.tvSpot
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.common.formatViewers
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private val WIDTH = 460.dp
private val GAP = 8.dp

/** The longest names that Twitch and Kick allow fit at this size. */
private val SMALLEST_NAME = 30.sp

/**
 * The big channel at the top of Spotlight: why it is there, whose it is, what is on, and the way in. Everything stands
 * where it is drawn, whatever the names are.
 */
@Composable
internal fun BigPick(
    stream: Stream,
    model: TvModel,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(start = SpaceTokens.Tv.contentStart, top = 58.dp)) {
        About(stream)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val focused by model.rememberFocused(TvSpot.Watch)
            val said = stringResource(R.string.tv_watch_channel, stream.displayName)
            TvPill(
                stringResource(R.string.tv_watch),
                focused,
                Modifier.tvSpot(TvSpot.Watch, model).semantics { contentDescription = said },
                ground = Tokens.color.surfaceHigh,
            )
            TvPill(
                stringResource(CommonR.string.go_to_channel),
                focused = false,
                Modifier.later(Feature.CHANNEL_PAGE),
                ground = Tokens.color.surfaceHigh,
            )
        }
    }
}

@Composable
private fun About(stream: Stream) {
    val colors = Tokens.color
    val texts = TextTokens.Tv
    Column(Modifier.width(WIDTH), verticalArrangement = Arrangement.spacedBy(GAP)) {
        Text(stringResource(R.string.tv_popular_now), Modifier.line(21.dp), colors.accent, style = texts.button)
        Text(
            stream.displayName,
            Modifier.testTag("pick").line(57.dp).semantics { heading() },
            colors.text,
            autoSize = TextAutoSize.StepBased(SMALLEST_NAME, texts.hero.fontSize, stepSize = 1.sp),
            style = texts.hero,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stream.title,
            Modifier.line(25.dp),
            colors.text,
            style = texts.heroTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Numbers(stream)
    }
}

/** What is on and how many watch. A long category is cut before the viewers are. */
@Composable
private fun Numbers(stream: Stream) {
    val color = Tokens.color.textQuiet
    val style = TextTokens.Tv.heroDetail
    Row(Modifier.line(21.dp).semantics(mergeDescendants = true) {}) {
        val category = stream.category?.name.orEmpty()
        if (category.isNotBlank()) {
            Text(
                category,
                Modifier.weight(1f, fill = false).alignByBaseline(),
                color,
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("   ·   ", Modifier.alignByBaseline(), color, style = style, maxLines = 1)
        }
        val watching = stringResource(R.string.tv_watching, formatViewers(stream.viewers))
        Text(watching, Modifier.alignByBaseline(), color, style = style, maxLines = 1)
    }
}

/** Takes exactly this much height. Scripts that are taller than Geist reach a little beyond it. */
private fun Modifier.line(height: Dp): Modifier = height(height).wrapContentHeight(unbounded = true)
