package io.github.kemurixd.lurk.android.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** What stands on a page of live channels when there are none, with its one button. */
@Composable
internal fun TvPageMessage(
    page: LivePage,
    model: TvModel,
) {
    when (page) {
        LivePage.Offline -> Offline(model)
        is LivePage.NotResponding -> NotResponding(page, model)
        is LivePage.Quiet -> Quiet(page, model)
        LivePage.Loading, is LivePage.Channels -> Unit
    }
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
