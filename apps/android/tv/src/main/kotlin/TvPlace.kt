package io.github.kemurixd.lurk.android.tv

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.common.Features
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** The places in the menu on the left, from top to bottom. */
internal enum class TvPlace(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
) {
    SPOTLIGHT(R.string.tv_spotlight, CommonR.drawable.ic_star),
    FOLLOWING(CommonR.string.tab_following, CommonR.drawable.ic_heart),
    BROWSE(CommonR.string.tab_browse, CommonR.drawable.ic_grid),
    SEARCH(CommonR.string.tab_search, CommonR.drawable.ic_search),
    SETTINGS(R.string.tv_settings, CommonR.drawable.ic_sliders),
    ;

    /** Whether its page exists. The focus skips the others. */
    val isReady: Boolean
        get() =
            when (this) {
                SPOTLIGHT -> false
                FOLLOWING, BROWSE -> true
                SEARCH -> Features.ready(Feature.SEARCH)
                SETTINGS -> Features.ready(Feature.SETTINGS)
            }
}
