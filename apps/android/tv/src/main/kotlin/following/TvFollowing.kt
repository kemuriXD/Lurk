package io.github.kemurixd.lurk.android.tv.following

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.kemurixd.lurk.android.common.ui.later
import io.github.kemurixd.lurk.android.tv.R
import io.github.kemurixd.lurk.android.tv.TvHeader
import io.github.kemurixd.lurk.android.tv.TvMessage
import io.github.kemurixd.lurk.android.tv.TvModel
import io.github.kemurixd.lurk.android.tv.TvPill
import io.github.kemurixd.lurk.android.tv.TvSpot
import io.github.kemurixd.lurk.android.tv.rememberFocused
import io.github.kemurixd.lurk.android.tv.tvSpot
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Following while signed out of both services. */
@Composable
internal fun TvFollowing(
    model: TvModel,
    modifier: Modifier = Modifier,
) {
    val focused by model.rememberFocused(TvSpot.BrowseLive)
    Box(modifier.fillMaxSize()) {
        TvHeader(stringResource(CommonR.string.tab_following))
        TvMessage(stringResource(CommonR.string.following_title), stringResource(R.string.tv_following_text)) {
            TvPill(
                stringResource(R.string.tv_sign_in_phone),
                focused = false,
                Modifier.later(Feature.SIGN_IN),
                marks = Platform.entries,
            )
            TvPill(
                stringResource(CommonR.string.browse_live),
                focused,
                Modifier.tvSpot(TvSpot.BrowseLive, model),
            )
        }
    }
}
