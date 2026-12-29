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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.IntRect

/** Where a page wants the video, see [videoHole]. */
@Stable
class VideoPlace internal constructor() {
    /** Told anew each time the hole is placed, since the same coordinates then mean another place. */
    internal var hole by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())

    /** Where the video was last. It stays there, hidden by the pages, while none of them has a hole for it. */
    internal var last: IntRect? = null
}

@Composable
fun rememberVideoPlace(): VideoPlace = remember { VideoPlace() }

/**
 * Shows the video that lies under the pages here. It clears whatever was drawn before it, so this page's own
 * background is no hindrance, and what is drawn in it or after it lies over the video.
 */
fun Modifier.videoHole(place: VideoPlace): Modifier =
    onPlaced { place.hole = it }
        .drawBehind { drawRect(Color.Black, blendMode = BlendMode.Clear) }
