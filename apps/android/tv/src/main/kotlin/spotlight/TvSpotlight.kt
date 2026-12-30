package io.github.kemurixd.lurk.android.tv.spotlight

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.tv.FramesLater
import io.github.kemurixd.lurk.android.tv.Later
import io.github.kemurixd.lurk.android.tv.MessagePill
import io.github.kemurixd.lurk.android.tv.TvModel
import io.github.kemurixd.lurk.android.tv.TvPageMessage
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.rememberMessage
import io.github.kemurixd.lurk.android.tv.tvSpot
import io.github.kemurixd.lurk.feature.browse.LivePage

/** How far the closed menu reaches in from the edge. */
private val MENU_WIDTH = 92.dp

/** Spotlight: one big channel, and under it a row of live channels with the name of the next row. */
@Composable
internal fun TvSpotlight(
    model: TvModel,
    now: () -> Long,
    modifier: Modifier = Modifier,
) {
    val state = model.spotlight.state
    val message = rememberMessage(model.spotlight.notResponding)
    Box(modifier.fillMaxSize()) {
        when (val page = state.page) {
            is LivePage.Channels -> {
                state.picked?.let {
                    BigPicture(it)
                    FramesLater(Later.BIG_CHANNEL, model) { BigPick(it, model) }
                }
                FramesLater(Later.CARDS, model) { SpotlightRows(model, now) }
            }

            LivePage.Loading -> {
                SpotlightLoading(Modifier.tvSpot(TvSpot.Loading, model))
            }

            else -> {
                TvPageMessage(page, model)
            }
        }
        // In the middle of the space beside the menu.
        Box(Modifier.padding(start = MENU_WIDTH, top = 20.dp).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            MessagePill(message, model)
        }
    }
}
