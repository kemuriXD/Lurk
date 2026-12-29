package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens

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
    val drawn: () -> Unit = {},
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
    Spacer(
        modifier
            .size(size)
            .drawWithContent {
                drawContent()
                drawCircle(color, this.size.minDimension * DOT_SHARE)
            }.then(DotElement(live && moving && ring, probe))
            .drawBehind {
                probe.drawn()
                if (ring) drawCircle(color)
            },
    )
}

private const val SIZE = 14
private const val DOT_SHARE = 0.25f
private const val RING_ALPHA = 0.3f

private data class DotElement(
    val pulses: Boolean,
    val probe: DotProbe,
) : ModifierNodeElement<DotNode>() {
    override fun create() = DotNode(pulses, probe)

    override fun update(node: DotNode) = node.update(pulses, probe)
}

private class DotNode(
    private var pulses: Boolean,
    private var probe: DotProbe,
) : Modifier.Node(),
    LayoutModifierNode,
    CompositionLocalConsumerModifierNode {
    /** The clock of the page, while this dot moves with it. */
    private var clock: DotClock? = null

    override fun onAttach() = follow()

    override fun onDetach() = unfollow()

    private fun follow() {
        if (!pulses || clock != null) return
        val shared = currentValueOf(LocalDotClock)
        clock =
            (shared ?: DotClock(currentValueOf(LocalContext), coroutineScope).also { it.start() })
                .also { it.join(this) }
    }

    private fun unfollow() {
        clock?.leave(this)
        clock = null
    }

    fun update(
        pulses: Boolean,
        probe: DotProbe,
    ) {
        this.pulses = pulses
        this.probe = probe
        if (pulses) follow() else unfollow()
    }

    /**
     * The ring is drawn once, at its full size. A step only changes its layer: recording layers again costs a second
     * frame on older systems, and that ten times a second for as long as a page is open.
     */
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val inside = measurable.measure(constraints)
        return layout(inside.width, inside.height) {
            inside.placeWithLayer(0, 0) {
                probe.redraw()
                compositingStrategy = CompositingStrategy.ModulateAlpha
                val at = clock?.step
                val grown = if (at == null) 1f else at.toFloat() / DOT_STEPS
                scaleX = 2 * DOT_SHARE + (1 - 2 * DOT_SHARE) * grown
                scaleY = scaleX
                alpha = if (at == null) RING_ALPHA else 2 * RING_ALPHA * (1 - grown)
            }
        }
    }
}
