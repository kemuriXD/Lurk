package io.github.kemurixd.lurk.android.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kemurixd.lurk.android.common.ui.FocusLook
import io.github.kemurixd.lurk.android.common.ui.UsualTime
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.common.ui.tvFocus
import io.github.kemurixd.lurk.core.model.Platform
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val IN_MILLIS = 200
private const val OUT_MILLIS = 150

/** From how far above its place it comes. */
private val DROP = 12.dp

private val BUTTON_HEIGHT = 34.dp

/** It has to stand out on a picture as well, so it has a ground of its own. */
private val Ground = Color(0xF01F2024)
private val ButtonGround = Color(0x24FFFFFF)
private val Alert = Color(0xFFF5B84B)

/** How far the message about a service has come. What isn't null at the start is simply there. */
@Stable
internal class MessageOnItsWay(
    first: Platform?,
) {
    private val start = if (first == null) 0f else 1f
    private val moved = Animatable(start)
    private val seen = Animatable(start)

    /** The service that is named, also while the message goes. */
    var about by mutableStateOf(first)
        private set

    /** False on its way out, when there is nothing to press any more, nor to read out. */
    var isThere by mutableStateOf(first != null)
        private set

    /** How much of the way it has made, from 0 to 1. To be read while placing or in layers only. */
    val way: Float get() = moved.value

    val strength: Float get() = seen.value

    suspend fun follow(platform: Platform?) {
        if (platform != null) about = platform
        isThere = platform != null
        val to = if (platform == null) 0f else 1f
        val time = tween<Float>(if (platform == null) OUT_MILLIS else IN_MILLIS)
        coroutineScope {
            launch { moved.animateTo(to, time) }
            // With less motion nothing moves, but it still fades.
            withContext(UsualTime) { seen.animateTo(to, time) }
        }
        if (platform == null) about = null
    }
}

@Composable
internal fun rememberMessage(platform: Platform?): MessageOnItsWay {
    val message = remember { MessageOnItsWay(platform) }
    LaunchedEffect(message, platform) { message.follow(platform) }
    return message
}

/**
 * A small message about a service that doesn't respond, while the list can still be used. It stands in the middle of
 * the screen, [top] below its edge, and takes no focus itself.
 */
@Composable
internal fun BoxScope.MessagePill(
    message: MessageOnItsWay,
    model: TvModel,
    top: Dp,
) {
    val platform = message.about ?: return
    Row(
        Modifier
            .align(Alignment.TopCenter)
            .padding(top = top)
            .graphicsLayer {
                alpha = message.strength
                translationY = (message.way - 1f) * DROP.toPx()
            }.then(if (message.isThere) Modifier.testTag("message") else Modifier.clearAndSetSemantics {})
            .height(48.dp)
            .background(Ground, CircleShape)
            .padding(start = 20.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(CommonR.drawable.ic_alert), contentDescription = null, Modifier.size(20.dp), tint = Alert)
        Text(
            stringResource(CommonR.string.not_responding, platform.label),
            Modifier.padding(end = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = Tokens.color.text,
            style = TextTokens.Tv.chip.copy(fontSize = 16.sp),
            maxLines = 1,
        )
        TryAgain(model)
    }
}

@Composable
private fun TryAgain(model: TvModel) {
    val colors = Tokens.color
    val focused by model.rememberFocused(TvSpot.TryAgain)
    Box(
        Modifier
            .tvSpot(TvSpot.TryAgain, model)
            .height(BUTTON_HEIGHT)
            .background(ButtonGround, CircleShape)
            .tvFocus(FocusLook.FILL, BUTTON_HEIGHT / 2, colors.text) { focused }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(CommonR.string.try_again),
            color = if (focused) colors.onText else colors.text,
            style = TextTokens.Tv.button.copy(fontSize = 15.sp),
            maxLines = 1,
        )
    }
}
