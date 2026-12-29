package io.github.kemurixd.lurk.android.common.ui

import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The dot that says a channel is live, with a soft ring that slowly grows and fades while [moving]. [size] is the
 * whole of it, twice as wide as the dot. Without [ring] there is only the dot, in the same place.
 */
@Composable
fun LiveDot(
    live: Boolean,
    moving: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = SIZE.dp,
    ring: Boolean = true,
) {
    LiveDot(live, moving, NoProbe, modifier, size, ring)
}

/** Lets a test count how often a dot is composed and asks to be drawn again. */
internal class DotProbe(
    val composed: () -> Unit,
    val redraw: () -> Unit,
)

private val NoProbe = DotProbe(composed = {}, redraw = {})

@Composable
internal fun LiveDot(
    live: Boolean,
    moving: Boolean,
    probe: DotProbe,
    modifier: Modifier = Modifier,
    size: Dp = SIZE.dp,
    ring: Boolean = true,
) {
    SideEffect(probe.composed)
    val color = if (live) Tokens.color.live else Tokens.color.textQuiet
    // A layer of its own, so that a step of the ring doesn't record the row around it again.
    Spacer(modifier.size(size).graphicsLayer().then(DotElement(color, live && moving, ring, probe.redraw)))
}

private const val SIZE = 14
private const val DOT_SHARE = 0.25f
private const val RING_ALPHA = 0.3f
private const val STEP_MILLIS = 100L
private const val STEPS = 20

private data class DotElement(
    val color: Color,
    val pulses: Boolean,
    val ring: Boolean,
    val onRedraw: () -> Unit,
) : ModifierNodeElement<DotNode>() {
    override fun create() = DotNode(color, pulses, ring, onRedraw)

    override fun update(node: DotNode) = node.update(color, pulses, ring, onRedraw)
}

private class DotNode(
    private var color: Color,
    private var pulses: Boolean,
    private var ring: Boolean,
    private var onRedraw: () -> Unit,
) : Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {
    /** Where the ring is in its beat, or null while it stands still at the size drawn in the designs. */
    private var step: Int? = null

    override fun onAttach() {
        coroutineScope.launch {
            while (true) {
                // The frame's own time, so every dot on screen is at the same step and they are drawn together.
                val now = withFrameMillis { it }
                val next = if (pulses && motionAllowed()) ((now / STEP_MILLIS) % STEPS).toInt() else null
                if (next != step) {
                    step = next
                    onRedraw()
                    invalidateDraw()
                }
                delay(STEP_MILLIS - now % STEP_MILLIS)
            }
        }
    }

    fun update(
        color: Color,
        pulses: Boolean,
        ring: Boolean,
        onRedraw: () -> Unit,
    ) {
        this.color = color
        this.pulses = pulses
        this.ring = ring
        this.onRedraw = onRedraw
        invalidateDraw()
    }

    private fun motionAllowed(): Boolean =
        Settings.Global.getFloat(
            currentValueOf(LocalContext).contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) != 0f

    override fun ContentDrawScope.draw() {
        val full = size.minDimension / 2
        val dot = size.minDimension * DOT_SHARE
        val at = step
        if (ring && at == null) {
            drawCircle(color, full, alpha = RING_ALPHA)
        } else if (ring && at != null) {
            val grown = at.toFloat() / STEPS
            drawCircle(color, dot + (full - dot) * grown, alpha = 2 * RING_ALPHA * (1 - grown))
        }
        drawCircle(color, dot)
    }
}
