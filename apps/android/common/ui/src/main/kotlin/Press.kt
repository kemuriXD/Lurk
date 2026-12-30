package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far things give way under a finger. */
object Press {
    const val BUTTON = 0.94f
    const val CARD = 0.97f
}

private const val DOWN_MILLIS = 80
private const val BACK_MILLIS = 200

/**
 * Lets this shrink [to] a share of its size while it is pressed. Only its layer changes. The press itself never waits
 * for it, and with less motion the size stays.
 */
fun Modifier.pressed(
    source: InteractionSource,
    to: Float,
): Modifier = this then PressElement(source, to)

/** The same for what is pressed with a key: [isDown] says whether it is held down now. A new [key] means a new one. */
fun Modifier.pressed(
    key: Any,
    to: Float,
    isDown: () -> Boolean,
): Modifier = this then PressElement(key, to, isDown)

/** Without [isDown] the [key] is the source of the presses. */
private class PressElement(
    private val key: Any,
    private val to: Float,
    private val isDown: (() -> Boolean)? = null,
) : ModifierNodeElement<PressNode>() {
    override fun create() = PressNode(key, to, isDown)

    override fun update(node: PressNode) = node.update(key, to, isDown)

    override fun equals(other: Any?) = other is PressElement && key == other.key && to == other.to

    override fun hashCode() = 31 * key.hashCode() + to.hashCode()

    override fun InspectorInfo.inspectableProperties() {
        name = "pressed"
        properties["to"] = to
    }
}

private class PressNode(
    private var key: Any,
    private var to: Float,
    private var isDown: (() -> Boolean)?,
) : Modifier.Node(),
    LayoutModifierNode,
    ObserverModifierNode {
    private val share = Animatable(1f)
    private var watching: Job? = null
    private var down: Job? = null
    private var back: Job? = null

    override fun onAttach() {
        startOver()
        watch()
    }

    /** A list may use this again for another row. */
    override fun onReset() = startOver()

    private fun startOver() {
        down = null
        if (share.value != 1f) coroutineScope.launch { share.snapTo(1f) }
    }

    fun update(
        key: Any,
        to: Float,
        isDown: (() -> Boolean)?,
    ) {
        this.key = key
        this.to = to
        this.isDown = isDown
        watch()
    }

    private fun watch() {
        watching?.cancel()
        val source = key as? InteractionSource
        if (source == null) {
            onObservedReadsChanged()
        } else {
            watching =
                coroutineScope.launch {
                    source.interactions.collect {
                        when (it) {
                            is PressInteraction.Press -> press(coroutineScope)
                            is PressInteraction.Release -> release(coroutineScope)
                            is PressInteraction.Cancel -> down?.cancel().also { release(coroutineScope) }
                        }
                    }
                }
        }
    }

    override fun onObservedReadsChanged() {
        var held = false
        observeReads { held = isDown?.invoke() == true }
        if (held) press(coroutineScope) else release(coroutineScope)
    }

    private fun press(scope: CoroutineScope) {
        if (scope.coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return
        back?.cancel()
        down = scope.launch { share.animateTo(to, tween(DOWN_MILLIS)) }
    }

    private fun release(scope: CoroutineScope) {
        val before = down ?: return
        down = null
        back =
            scope.launch {
                // A quick tap is seen as well: it goes all the way down first.
                before.join()
                share.animateTo(1f, tween(BACK_MILLIS))
            }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val inside = measurable.measure(constraints)
        return layout(inside.width, inside.height) {
            inside.placeWithLayer(0, 0) {
                scaleX = share.value
                scaleY = share.value
            }
        }
    }
}
