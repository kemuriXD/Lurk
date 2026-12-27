package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.stateDescription
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.common.Features

private const val LATER_ALPHA = 0.4f

/**
 * For a control that is drawn before the page behind it exists: dimmed, read out as not available, and no press
 * reaches it. The control itself should have nothing to do when pressed, since a screen reader doesn't touch.
 */
fun Modifier.later(feature: Feature): Modifier = if (Features.ready(feature)) this else notYet()

/** The same for a control that has no [Feature] of its own. */
fun Modifier.notYet(): Modifier =
    alpha(LATER_ALPHA)
        .then(NotYetElement)
        // Presses only, so that a swipe starting here still scrolls.
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                        .changes
                        .filter { it.changedToDown() || it.changedToUp() }
                        .forEach { it.consume() }
                }
            }
        }

private data object NotYetElement : ModifierNodeElement<NotYetNode>() {
    override fun create() = NotYetNode()

    override fun update(node: NotYetNode) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "later"
    }
}

private class NotYetNode :
    Modifier.Node(),
    SemanticsModifierNode,
    CompositionLocalConsumerModifierNode {
    override val shouldMergeDescendantSemantics: Boolean get() = true

    override fun SemanticsPropertyReceiver.applySemantics() {
        disabled()
        stateDescription = currentValueOf(LocalContext).getString(R.string.not_available_yet)
    }
}
