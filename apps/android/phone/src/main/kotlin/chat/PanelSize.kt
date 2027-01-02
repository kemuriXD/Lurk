package io.github.kemurixd.lurk.android.phone.chat

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The measures of what is open over chat, which are smaller on a phone held sideways. */
@Immutable
internal data class PanelSize(
    val isSideways: Boolean,
    val start: Dp,
    val end: Dp,
    val option: Dp,
    /** A row of the settings. */
    val setting: Dp,
    val highlight: Dp,
    val slider: Dp,
    val section: Dp,
) {
    companion object {
        val Upright =
            PanelSize(
                isSideways = false,
                start = 20.dp,
                end = 20.dp,
                option = 60.dp,
                setting = 60.dp,
                highlight = 52.dp,
                slider = 82.dp,
                section = 32.dp,
            )
        val Sideways =
            PanelSize(
                isSideways = true,
                start = 12.dp,
                end = 26.dp,
                option = 50.dp,
                setting = 48.dp,
                highlight = 42.dp,
                slider = 72.dp,
                section = 28.dp,
            )
    }
}
