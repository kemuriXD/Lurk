package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val GROWS_BY = 0.08f
private const val GROW_MILLIS = 180
private const val LINE_MILLIS = 120

/** How far a card of a TV list has come out of its row because it is the chosen one. To be read in layers only. */
@Stable
internal class Lift(
    isChosen: Boolean,
) {
    private val share = Animatable(if (isChosen) 1f else 0f)
    private val shown = Animatable(if (isChosen) 1f else 0f)

    /** With less motion the card keeps its size, and gets a little brighter instead. */
    var isStill by mutableStateOf(false)
        private set

    /** The size of the picture, as a share of its usual one. */
    val scale: Float get() = if (isStill) 1f else 1f + GROWS_BY * share.value

    /** The strength of the outline. */
    val line: Float get() = shown.value

    suspend fun follow(isChosen: Boolean) {
        val to = if (isChosen) 1f else 0f
        isStill = currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f
        // At its usual pace with less motion too, because nothing moves.
        withContext(UsualTime) {
            launch { shown.animateTo(to, tween(LINE_MILLIS)) }
            share.animateTo(to, tween(GROW_MILLIS))
        }
    }
}

/** What is chosen when it is first shown is simply there. A change of [isChosen] composes nothing. */
@Composable
internal fun rememberLift(isChosen: () -> Boolean): Lift {
    val asked by rememberUpdatedState(isChosen)
    val lift = remember { Lift(Snapshot.withoutReadObservation { isChosen() }) }
    LaunchedEffect(lift) { snapshotFlow { asked() }.collectLatest(lift::follow) }
    return lift
}
