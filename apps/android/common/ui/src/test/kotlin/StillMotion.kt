package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.ui.MotionDurationScale

/** What the system hands to every animation while the viewer has asked for less motion. */
internal object StillMotion : MotionDurationScale {
    override val scaleFactor = 0f
}
