package io.github.kemurixd.lurk.android.phone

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
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import kotlinx.coroutines.delay
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** The side of the square the logo is drawn in. */
private const val LOGO_SIZE = 120

/**
 * How far above the middle of the screen that square sits, the same as in the system's opening picture. Any higher and
 * the circle the system cuts its picture to would take the letter's corner off.
 */
private const val LOGO_RAISE = 28.5f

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
 */
@Composable
fun WithOpening(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var seen by rememberSaveable { mutableStateOf(false) }
    var playing by remember { mutableStateOf(!seen) }
    Box(modifier.fillMaxSize()) {
        content()
        if (playing) {
            Opening {
                playing = false
            }
            LaunchedEffect(Unit) { seen = true }
        }
    }
}

@Composable
private fun Opening(onEnd: () -> Unit) {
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
        Box(Modifier.offset(y = (-LOGO_RAISE).dp).size(LOGO_SIZE.dp).testTag(OpeningTags.LOGO)) {
            Image(
                painterResource(CommonR.drawable.opening_face),
                contentDescription = null,
                modifier =
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = if (face.value > 0f) 1f else 0f
                        translationX = (face.value - 1f) * FACE_HIDDEN.dp.toPx()
                    },
            )
            Image(
                painterResource(CommonR.drawable.opening_letter),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
