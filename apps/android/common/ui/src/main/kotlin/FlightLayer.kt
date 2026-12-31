package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import io.github.kemurixd.lurk.android.common.ui.images.Preview
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.common.ui.video.VideoPlace
import io.github.kemurixd.lurk.android.common.ui.video.VideoUnderPages

/**
 * The [list], the [page] of a stream and the preview on its way between them, with the one [video] of the window under
 * it all. [place] is where the page has the video, and [hasVideo] says whether that can be seen there. [corner] is how
 * round the picture of a card is.
 *
 * There is no list once a stream is open, so that nothing is loaded or drawn behind it. On the way back the page still
 * lies on top, but takes no press any more.
 */
@Composable
fun FlightLayer(
    flight: PreviewFlight,
    place: VideoPlace,
    places: PlacesOnScreen,
    corner: Dp,
    hasVideo: Boolean,
    video: @Composable () -> Unit,
    list: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable () -> Unit,
) {
    SideEffect { place.isHeld = !flight.isOpen }
    LaunchedEffect(flight, flight.starts) {
        flight.fly(hasVideo) { place.picture() != null }
        flight.clear()
    }
    VideoUnderPages(place, video, modifier) {
        if (flight.hasList) {
            val isSeen = !flight.isOpen || flight.isFlying
            Box(
                Modifier
                    .then(if (isSeen) Modifier else Modifier.unplaced())
                    .then(if (flight.isOpen) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                CompositionLocalProvider(LocalPlaces provides places, content = list)
            }
        }
        if (flight.isFlying) {
            Ground(flight)
            FlyingPreview(flight, place, corner, showsVideo = hasVideo && !flight.isOpen)
        }
        if (flight.isOpen || flight.isFlying) {
            Box(
                Modifier
                    .then(if (flight.isOpen) Modifier else Modifier.outOfReach().clearAndSetSemantics {})
                    .graphicsLayer { alpha = flight.page },
            ) { page() }
        }
    }
}

/** Neither drawn nor touched. */
private fun Modifier.unplaced(): Modifier =
    layout { measurable, constraints ->
        measurable.measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {}
    }

/** Drawn where it is, but for touches somewhere else: they go to what lies below. */
private fun Modifier.outOfReach(): Modifier =
    drawWithContent { translate(left = -AWAY) { this@drawWithContent.drawContent() } }
        .offset { IntOffset(AWAY.toInt(), 0) }

/** Beyond every screen. */
private const val AWAY = 20_000f

/** What the list disappears into. */
@Composable
private fun Ground(flight: PreviewFlight) {
    val color = Tokens.color.background
    Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = flight.progress }.background(color))
}

/**
 * The preview on its way. It has the size of the video from the start and is only moved and scaled, so nothing is
 * measured or drawn anew. If it [showsVideo], that is seen in its place until the preview has come over it.
 */
@Composable
private fun FlyingPreview(
    flight: PreviewFlight,
    place: VideoPlace,
    corner: Dp,
    showsVideo: Boolean,
) {
    // Before the page is there the preview is as large as its card.
    val target = place.picture() ?: place.lastPicture() ?: flight.place(Rect.Zero)
    val size = with(LocalDensity.current) { target.size.toDpSize() }
    Box(
        Modifier
            .graphicsLayer {
                val now = flight.place(target)
                if (target.isEmpty) return@graphicsLayer
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = now.left
                translationY = now.top
                scaleX = now.width / target.width
                scaleY = now.height / target.height
                clip = true
                shape = RoundedCornerShape(corner.toPx() * (1 - flight.straight) / scaleX)
            }.testTag(FlightTags.PREVIEW)
            .size(size),
    ) {
        if (showsVideo) {
            Spacer(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = flight.presence
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }.drawBehind { drawRect(Color.Black, blendMode = BlendMode.DstOut) },
            )
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = flight.presence * flight.cover }) {
            var isThere by remember(flight.picture) { mutableStateOf(false) }
            if (!isThere) Spacer(Modifier.fillMaxSize().background(Color.Black))
            flight.picture?.let { Preview(it, flight.channel ?: it, Modifier.fillMaxSize()) { isThere = it } }
        }
    }
}
