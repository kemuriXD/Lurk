package io.github.kemurixd.lurk.android.common.ui.video

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberPresentationState
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What [player] shows, in its own shape in the middle of the space given, on black. [onPicture] is told whether the
 * [stream] has shown a picture: not until its first one, and from then on its last one stays, also while it is loaded
 * again. Until then something has to lie over the surface, which may still hold the stream before. The surface is made
 * once and kept through every change of stream, player and size.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(
    player: Player?,
    stream: Any?,
    onPicture: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var surface by remember { mutableStateOf<VideoSurfaceView?>(null) }
    // Each stream starts over with waiting for its first picture.
    val presentation = key(stream) { rememberPresentationState(player, keepContentOnReset = true) }
    Box(modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = ::VideoSurfaceView,
            modifier = Modifier.fitVideo(presentation.videoSizeDp),
            update = { surface = it },
        )
    }
    val tell by rememberUpdatedState(onPicture)
    LaunchedEffect(stream, presentation.coverSurface) { tell(!presentation.coverSurface) }
    val view = surface ?: return
    val frame = presentation.videoSizeDp?.let { player?.frameSize() }
    SideEffect { view.showVideo(frame) }
    DisposableEffect(view, player) {
        val drawing = player?.takeIf { it.isCommandAvailable(Player.COMMAND_SET_VIDEO_SURFACE) }
        drawing?.setVideoSurfaceView(view)
        onDispose { drawing?.clearVideoSurfaceView(view) }
    }
}

private fun Player.frameSize(): IntSize? =
    videoSize.takeIf { it.width > 0 && it.height > 0 }?.let { IntSize(it.width, it.height) }

/** How far the video's shape may be from that of its space and still fill it. */
private const val FILL_TOLERANCE = 0.01f

/**
 * How large [video] is drawn in [area]: as large as fits, and all of the area when the shapes differ by no more than
 * rounding, so that no line of black is left at an edge.
 */
internal fun videoFitSize(
    area: IntSize,
    video: IntSize,
): IntSize {
    if (minOf(area.width, area.height, video.width, video.height) <= 0) return area
    val areaShape = area.width.toFloat() / area.height
    val videoShape = video.width.toFloat() / video.height
    return when {
        abs(videoShape / areaShape - 1f) <= FILL_TOLERANCE -> area
        videoShape > areaShape -> IntSize(area.width, (area.width / videoShape).roundToInt())
        else -> IntSize((area.height * videoShape).roundToInt(), area.height)
    }
}

private fun Modifier.fitVideo(video: Size?): Modifier =
    layout { measurable, constraints ->
        val area = IntSize(constraints.maxWidth, constraints.maxHeight)
        val size = video?.let { videoFitSize(area, IntSize(it.width.roundToInt(), it.height.roundToInt())) } ?: area
        val placeable = measurable.measure(Constraints.fixed(size.width, size.height))
        layout(area.width, area.height) {
            placeable.place((area.width - size.width) / 2, (area.height - size.height) / 2)
        }
    }
