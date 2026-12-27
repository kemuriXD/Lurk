package io.github.kemurixd.lurk.android.common.ui

import androidx.annotation.DrawableRes
import io.github.kemurixd.lurk.feature.common.Feature

/** One place in the bar. [later] names what has to exist before it can be chosen. */
data class TabItem(
    val label: String,
    @param:DrawableRes val icon: Int,
    val later: Feature? = null,
)
