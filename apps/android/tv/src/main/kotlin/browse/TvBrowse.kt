package io.github.kemurixd.lurk.android.tv.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.android.tv.TvChip
import io.github.kemurixd.lurk.android.tv.TvHeader
import io.github.kemurixd.lurk.android.tv.TvMessage
import io.github.kemurixd.lurk.android.tv.TvModel
import io.github.kemurixd.lurk.android.tv.TvNotice
import io.github.kemurixd.lurk.android.tv.TvPill
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.rememberFocused
import io.github.kemurixd.lurk.android.tv.tvSpot
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Browse, Live channels. */
@Composable
internal fun TvBrowse(
    model: TvModel,
    now: () -> Long,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        when (val page = model.live.page) {
            is LivePage.Channels -> TvGrid(model, now)
            LivePage.Loading -> TvLoading(Modifier.tvSpot(TvSpot.Loading, model))
            LivePage.Offline -> Offline(model)
            is LivePage.NotResponding -> NotResponding(page, model)
            is LivePage.Quiet -> Quiet(page, model)
        }
        Header(model)
        model.notResponding?.let { Notice(it) }
    }
}

@Composable
private fun Header(model: TvModel) {
    TvHeader(stringResource(CommonR.string.tab_browse)) {
        TvChip(stringResource(CommonR.string.page_categories), chosen = false, Modifier.later(Feature.CATEGORIES))
        TvChip(
            stringResource(CommonR.string.page_live),
            chosen = true,
            Modifier.tvSpot(TvSpot.LiveChannels, model, chosen = true),
        ) { model.focused == TvSpot.LiveChannels }
        Spacer(Modifier.weight(1f))
        PlatformFilter.entries.forEach { filter ->
            val spot = TvSpot.Filter(filter)
            val chosen = filter == model.live.filter
            val said = filter.platform?.label ?: stringResource(CommonR.string.filter_both)
            TvChip(
                filter.platform?.label ?: stringResource(CommonR.string.filter_all),
                chosen,
                Modifier.tvSpot(spot, model, chosen).semantics { contentDescription = said },
            ) { model.focused == spot }
        }
    }
}

private val PlatformFilter.platform: Platform?
    get() =
        when (this) {
            PlatformFilter.ALL -> null
            PlatformFilter.TWITCH -> Platform.TWITCH
            PlatformFilter.KICK -> Platform.KICK
        }

@Composable
private fun BoxScope.Notice(platform: Platform) {
    TvNotice(
        stringResource(R.string.tv_not_responding, platform.label),
        Modifier.align(Alignment.BottomEnd).padding(end = SpaceTokens.Tv.margin, bottom = 30.dp),
    )
}

@Composable
private fun Offline(model: TvModel) {
    TvMessage(
        stringResource(CommonR.string.offline_title),
        stringResource(CommonR.string.offline_text),
        icon = CommonR.drawable.ic_wifi_off,
    ) { Answer(stringResource(CommonR.string.try_again), model) }
}

@Composable
private fun NotResponding(
    page: LivePage.NotResponding,
    model: TvModel,
) {
    val title =
        page.platform?.let { stringResource(CommonR.string.not_responding, it.label) }
            ?: stringResource(CommonR.string.neither_responding)
    TvMessage(title, text = null, icon = CommonR.drawable.ic_alert) {
        Answer(stringResource(CommonR.string.try_again), model)
    }
}

@Composable
private fun Quiet(
    page: LivePage.Quiet,
    model: TvModel,
) {
    val title =
        page.on?.let { stringResource(CommonR.string.quiet_on, it.label) } ?: stringResource(CommonR.string.quiet)
    val other = page.instead
    TvMessage(
        title,
        other?.let { stringResource(CommonR.string.quiet_instead, it.label) },
        icon = CommonR.drawable.ic_moon,
    ) {
        if (other == null) {
            Answer(stringResource(CommonR.string.try_again), model)
        } else {
            Answer(stringResource(CommonR.string.watch_instead, other.label), model, listOf(other))
        }
    }
}

@Composable
private fun Answer(
    title: String,
    model: TvModel,
    marks: List<Platform> = emptyList(),
) {
    val focused by model.rememberFocused(TvSpot.Answer)
    TvPill(title, focused, Modifier.tvSpot(TvSpot.Answer, model), marks)
}
