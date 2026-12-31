package io.github.kemurixd.lurk.android.common.ui.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntRect

/**
 * [pages] with the one [video] of the window under them. It is made once: pages come and go and the phone turns, and
 * it only moves to wherever the hole is. The pages are placed first, so it is there in the same frame.
 */
@Composable
fun VideoUnderPages(
    place: VideoPlace,
    video: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    pages: @Composable () -> Unit,
) {
    Layout(listOf(video, pages), modifier) { (videos, over), constraints ->
        val pagePlaceables = over.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            pagePlaceables.forEach { it.place(0, 0, zIndex = 1f) }
            val here = coordinates ?: return@layout
            place.hole?.takeIf { it.isAttached && !place.isHeld }?.let {
                place.last = here.localBoundingBoxOf(it, clipBounds = false).roundToIntRect()
            }
            if (place.last == null &&
                place.fillsPages
            ) {
                place.last =
                    IntRect(IntOffset.Zero, IntSize(constraints.maxWidth, constraints.maxHeight))
            }
            val at = place.last ?: return@layout
            videos.forEach { it.measure(Constraints.fixed(at.width, at.height)).place(at.topLeft) }
        }
    }
}
