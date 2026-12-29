package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.ui.MotionDurationScale

/** For what takes its time even when the viewer has asked for less motion, because nothing moves. */
internal object UsualTime : MotionDurationScale {
    override val scaleFactor = 1f
}
