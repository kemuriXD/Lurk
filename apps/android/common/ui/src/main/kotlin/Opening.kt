package io.github.kemurixd.lurk.android.common.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import kotlinx.coroutines.delay

/** How long the finished logo stands when it doesn't move. */
private const val STILL_MILLIS = 500L

/** A frame that comes later than this after the one before it is a late one. */
private const val LATE_NANOS = 50_000_000L

/** Nobody waits longer than this many frames for one that is on time. */
private const val MOST_LATE_FRAMES = 4

/**
 * The opening: on an empty screen the logo builds itself and looks at the viewer, and its pupil opens into [content].
 * [content] is there from the first frame, so it loads meanwhile. The opening plays once, not again after a rotation.
 * With the system's animations off, or on a slow device, the finished logo stands still for a moment instead.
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
    val context = LocalContext.current
    val still = remember { isStill(context) }
    val turns = remember { Turns(over = !playing || still) }
    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTurns provides turns, content)
        if (playing) {
            Opening(raise, still, onPupilOpens = turns::end) {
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
    still: Boolean,
    onPupilOpens: () -> Unit,
    onEnd: () -> Unit,
) {
    val pupilOpens by rememberUpdatedState(onPupilOpens)
    val end by rememberUpdatedState(onEnd)
    val millis = remember { Animatable(0f) }
    val pose = remember { OpeningPose() }
    val drawing = remember { with(Tokens.dark) { OpeningDrawing(background, letter = text, face = accent) } }
    LaunchedEffect(Unit) {
        if (still) {
            delay(STILL_MILLIS)
        } else {
            awaitSteadyFrames()
            millis.animateTo(OPENING_MILLIS.toFloat(), tween(OPENING_MILLIS, easing = LinearEasing)) {
                if (value >= PUPIL_OPENS_MILLIS) pupilOpens()
            }
        }
        end()
    }
    Spacer(
        Modifier
            .fillMaxSize()
            .testTag(OpeningTags.OPENING)
            // Nothing under it can be pressed before it can be seen.
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            }
            // A layer of its own, so that a frame of the opening doesn't draw the page under it again.
            .graphicsLayer()
            .drawBehind {
                // Read here and nowhere else: a new moment is a new drawing, and nothing is composed again.
                if (!still) pose.moveTo(millis.value)
                with(drawing) { draw(pose, raise) }
            },
    )
}

private fun isStill(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
        isSlowDevice(context)

/**
 * Waits for the first frame that is on time. The first ones of a cold start take long, and a movement that began with
 * them would be half over by the time it is seen.
 */
internal suspend fun awaitSteadyFrames() {
    var last = withFrameNanos { it }
    repeat(MOST_LATE_FRAMES) {
        val now = withFrameNanos { it }
        if (now - last <= LATE_NANOS) return
        last = now
    }
}
