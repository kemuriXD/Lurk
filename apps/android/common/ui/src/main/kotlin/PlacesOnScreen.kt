package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo

/**
 * Where the pictures of the lists are. Each is only looked for when somebody asks, so that a list that scrolls has
 * nothing to do for it.
 */
class PlacesOnScreen {
    private val marks = mutableMapOf<String, LayoutCoordinates>()

    /** Null when it isn't on the screen. */
    fun of(name: String): Rect? {
        val mark = marks[name]?.takeIf { it.isAttached && !it.boundsInRoot().isEmpty }
        // What is cut off by a list or the screen still flies as a whole.
        return mark?.run { findRootCoordinates().localBoundingBoxOf(this, clipBounds = false) }
    }

    internal fun put(
        name: String,
        at: LayoutCoordinates,
    ) {
        marks[name] = at
    }

    internal fun remove(
        name: String,
        at: LayoutCoordinates?,
    ) {
        if (marks[name] === at) marks -= name
    }
}

/** Null where nothing opens out of a picture. */
val LocalPlaces = staticCompositionLocalOf<PlacesOnScreen?> { null }

/** Can be found by [name] from now on. */
internal fun Modifier.placed(
    places: PlacesOnScreen?,
    name: String?,
): Modifier = if (places == null || name == null) this else this then PlacedElement(places, name)

private data class PlacedElement(
    private val places: PlacesOnScreen,
    private val name: String,
) : ModifierNodeElement<PlacedNode>() {
    override fun create() = PlacedNode(places, name)

    override fun update(node: PlacedNode) = node.update(places, name)

    override fun InspectorInfo.inspectableProperties() {
        this.name = "placed"
    }
}

private class PlacedNode(
    private var places: PlacesOnScreen,
    private var name: String,
) : Modifier.Node(),
    LayoutAwareModifierNode {
    private var at: LayoutCoordinates? = null

    override fun onPlaced(coordinates: LayoutCoordinates) {
        at = coordinates
        places.put(name, coordinates)
    }

    /** A list may use this again for another channel. */
    fun update(
        places: PlacesOnScreen,
        name: String,
    ) {
        this.places.remove(this.name, at)
        this.places = places
        this.name = name
        at?.let { places.put(name, it) }
    }

    override fun onDetach() {
        places.remove(name, at)
        at = null
    }
}
