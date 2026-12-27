package io.github.kemurixd.lurk.android.common.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import kotlinx.coroutines.delay

/** The side of the square the logo is drawn in. */
private const val LOGO_SIZE = 120

// Together well under a second.
private const val BEFORE_FACE_MILLIS = 100L
private const val FACE_MILLIS = 300
private const val WITH_FACE_MILLIS = 300L
private const val FADE_MILLIS = 150
private const val STILL_MILLIS = 500L

/** How far behind the letter the face starts, so that it looks out from behind it. */
private const val FACE_HIDDEN = 32f

/**
 * The opening: the logo of the system's opening picture, then its face looks out, and it fades into [content].
 * [content] is there from the first frame, so it loads meanwhile. The opening plays once, not again after a rotation.
 * The logo sits [raise] above the middle of the screen. [onEnd] is called once the content can be seen, also when the
 * opening has played before.
 */
@Composable
fun WithOpening(
    modifier: Modifier = Modifier,
    raise: Dp = 0.dp,
    onEnd: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val end by rememberUpdatedState(onEnd)
    var seen by rememberSaveable { mutableStateOf(false) }
    var playing by remember { mutableStateOf(!seen) }
    Box(modifier.fillMaxSize()) {
        content()
        if (playing) {
            Opening(raise) {
                playing = false
            }
            LaunchedEffect(Unit) { seen = true }
        }
        LaunchedEffect(playing) { if (!playing) end() }
    }
}

@Composable
private fun Opening(
    raise: Dp,
    onEnd: () -> Unit,
) {
    val end by rememberUpdatedState(onEnd)
    val context = LocalContext.current
    val still =
        remember {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }
    val face = remember { Animatable(if (still) 1f else 0f) }
    val cover = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        if (still) {
            delay(STILL_MILLIS)
        } else {
            delay(BEFORE_FACE_MILLIS)
            face.animateTo(1f, tween(FACE_MILLIS, easing = FastOutSlowInEasing))
            delay(WITH_FACE_MILLIS)
            cover.animateTo(0f, tween(FADE_MILLIS))
        }
        end()
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = cover.value }
            .testTag(OpeningTags.OPENING)
            .background(Tokens.color.background)
            // Nothing under it can be pressed before it can be seen.
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.offset(y = -raise).size(LOGO_SIZE.dp).testTag(OpeningTags.LOGO)) {
            Image(
                painterResource(R.drawable.opening_face),
                contentDescription = null,
                modifier =
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = if (face.value > 0f) 1f else 0f
                        translationX = (face.value - 1f) * FACE_HIDDEN.dp.toPx()
                    },
            )
            Image(
                painterResource(R.drawable.opening_letter),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
