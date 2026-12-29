package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.withContext

/** For what takes its time even when the viewer has asked for less motion, because nothing moves. */
private object UsualTime : MotionDurationScale {
    override val scaleFactor = 1f
}

/** How long the player's buttons take to come after a press, and to go again. */
const val CONTROLS_IN = 150
const val CONTROLS_OUT = 250

/**
 * Fades [content] in and out as [visible] says; what is visible from the start is simply there. Once it has faded out
 * it is gone. The system's own fades would jump with less motion, but a fade is what stands in for a movement then.
 */
@Composable
fun Fading(
    visible: Boolean,
    inMillis: Int,
    outMillis: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val strength = remember { Animatable(if (visible) 1f else 0f) }
    var isLeft by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) isLeft = true
        withContext(UsualTime) {
            strength.animateTo(if (visible) 1f else 0f, tween(if (visible) inMillis else outMillis))
        }
        if (!visible) isLeft = false
    }
    if (visible || isLeft) {
        Box(modifier.graphicsLayer { alpha = strength.value }) { content() }
    }
}
