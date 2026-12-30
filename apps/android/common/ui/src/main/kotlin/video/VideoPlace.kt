package io.github.kemurixd.lurk.android.common.ui.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize

/** Where a page wants the video, see [videoHole]. */
@Stable
class VideoPlace internal constructor(
    internal val fillsPages: Boolean,
) {
    /** Told anew each time the hole is placed, since the same coordinates then mean another place. */
    internal var hole by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())

    /** Where the video was last. It stays there, hidden by the pages, while none of them has a hole for it. */
    internal var last: IntRect? = null

    /** The page is going, and the video stays where it is. */
    internal var isHeld by mutableStateOf(false)

    /** The part of the hole that a preview fills, in the pages: the hole can be wider than any picture. */
    internal fun picture(): Rect? = if (isHeld || fillsPages || hole?.isAttached == true) lastPicture() else null

    internal fun lastPicture(): Rect? {
        val at = last
        if (at == null || at.isEmpty) return null
        val size = videoFitSize(at.size, PREVIEW_SHAPE)
        val beside = Offset((at.width - size.width) / 2f, (at.height - size.height) / 2f)
        return Rect(at.topLeft.toOffset() + beside, size.toSize())
    }
}

private val PREVIEW_SHAPE = IntSize(16, 9)

/** With [fillsPages] the video is as large as the pages, and its place is known before there is a hole for it. */
@Composable
fun rememberVideoPlace(fillsPages: Boolean = false): VideoPlace = remember { VideoPlace(fillsPages) }

/**
 * Shows the video that lies under the pages here. It clears whatever was drawn before it, so this page's own
 * background is no hindrance, and what is drawn in it or after it lies over the video.
 */
fun Modifier.videoHole(place: VideoPlace): Modifier =
    onPlaced { place.hole = it }
        .drawBehind { drawRect(Color.Black, blendMode = BlendMode.Clear) }
