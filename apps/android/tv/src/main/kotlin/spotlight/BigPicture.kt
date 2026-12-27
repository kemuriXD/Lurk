package io.github.kemurixd.lurk.android.tv.spotlight

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.images.Preview
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.key
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val FADE_MILLIS = 300

/** How long the picture of the channel before may stay while the new one's is on its way. */
private const val WAIT_MILLIS = 1_000L

/**
 * The big channel's picture, which fades into the page to the left and at the bottom. One gives way to the next once
 * that is there, without anything moving.
 */
@Composable
internal fun BigPicture(
    stream: Stream,
    modifier: Modifier = Modifier,
) {
    val stack = remember { PictureStack() }
    SideEffect { stack.show(stream) }
    Box(modifier.offset(x = 128.dp).size(832.dp, 468.dp)) {
        stack.pictures.forEach { picture ->
            key(picture.id) { Layer(picture, stack) }
        }
        Fades()
    }
}

@Composable
private fun Layer(
    picture: BigImage,
    stack: PictureStack,
) {
    val background = Tokens.color.background
    val ground = remember { Animatable(0f) }
    val image = remember { Animatable(0f) }
    val stream = picture.stream
    LaunchedEffect(picture) {
        val isThere = withTimeoutOrNull(WAIT_MILLIS) { snapshotFlow { picture.isThere }.filterNotNull().first() }
        picture.isAppearing = true
        if (isThere != true) {
            // Rather nothing than the picture of someone else for long.
            ground.animateTo(1f, tween(FADE_MILLIS))
            stack.covered(picture)
            snapshotFlow { picture.isThere }.first { it == true }
        }
        image.animateTo(1f, tween(FADE_MILLIS))
        stack.covered(picture)
    }
    val address = stream.thumbnailUrl
    LaunchedEffect(address) { if (address == null) picture.isThere = false }
    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.fillMaxSize().fade(ground::value).background(background))
        if (address != null) {
            Preview(address, stream.key, Modifier.fillMaxSize().fade(image::value), onAnswer = { picture.isThere = it })
        }
    }
}

/** Fades one opaque thing, which needs no picture of its own in between as several on top of each other would. */
private fun Modifier.fade(strength: () -> Float): Modifier =
    graphicsLayer {
        alpha = strength()
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }

/** The page's own colour over the picture, as strong as given at each place. */
@Suppress("MagicNumber")
@Composable
private fun Fades() {
    val page = Tokens.color.background
    val sideways =
        remember(page) { Brush.horizontalGradient(*page.at(0f to 1f, 0.3f to 0.86f, 0.62f to 0.25f, 1f to 0f)) }
    val down = remember(page) { Brush.verticalGradient(*page.at(0f to 0f, 0.45f to 0.1f, 0.72f to 0.8f, 1f to 1f)) }
    Spacer(Modifier.fillMaxSize().background(sideways).background(down))
}

private fun Color.at(vararg stops: Pair<Float, Float>): Array<Pair<Float, Color>> =
    stops.map { (place, strength) -> place to copy(alpha = strength) }.toTypedArray()
