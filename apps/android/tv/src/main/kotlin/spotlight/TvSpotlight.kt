package io.github.kemurixd.lurk.android.tv.spotlight

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.android.tv.TvModel
import io.github.kemurixd.lurk.android.tv.TvNotice
import io.github.kemurixd.lurk.android.tv.TvPageMessage
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.tvSpot
import io.github.kemurixd.lurk.feature.browse.LivePage

/** Spotlight: one big channel, and under it a row of live channels with the name of the next row. */
@Composable
internal fun TvSpotlight(
    model: TvModel,
    now: () -> Long,
    modifier: Modifier = Modifier,
) {
    val state = model.spotlight.state
    Box(modifier.fillMaxSize()) {
        when (val page = state.page) {
            is LivePage.Channels -> {
                state.picked?.let {
                    BigPicture(it)
                    BigPick(it, model)
                }
                SpotlightRows(model, now)
                page.notResponding?.let {
                    TvNotice(
                        stringResource(R.string.tv_not_responding, it.label),
                        Modifier.align(Alignment.TopEnd).padding(end = SpaceTokens.Tv.margin, top = 30.dp),
                    )
                }
            }

            LivePage.Loading -> {
                SpotlightLoading(Modifier.tvSpot(TvSpot.Loading, model))
            }

            else -> {
                TvPageMessage(page, model)
            }
        }
    }
}
