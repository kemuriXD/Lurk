package io.github.kemurixd.lurk.android.phone.watch

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.images.Preview
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val WIDE = 16f / 9f

/** How far a swipe has to go to count, so that a tap with a restless finger doesn't leave the stream. */
private val SWIPE = 40.dp

/**
 * One stream: the picture with the channel under it, or the picture alone once the phone is turned. [onTurn]
 * asks for the phone to be turned. [hasPicture] says whether the stream has shown one since it was opened.
 * [videoModifier] goes on the place for the picture. [insets] are the parts at the top of an upright phone that the
 * system draws on, also while it has hidden what it draws there, so that nothing moves as the phone turns. [chat] goes
 * under the channel, as long as the phone is upright.
 *
 * Unless it [isActive] it is on the way back to the lists. While the preview [isOnItsWay] the page has nothing in the
 * place of the video.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WatchScreen(
    state: WatchUiState,
    onIntent: (WatchIntent) -> Unit,
    onTurn: (Way) -> Unit,
    hasPicture: Boolean,
    now: () -> Instant,
    modifier: Modifier = Modifier,
    videoModifier: Modifier = Modifier,
    isActive: Boolean = true,
    isOnItsWay: () -> Boolean = { false },
    insets: WindowInsets = WindowInsets.statusBarsIgnoringVisibility.union(WindowInsets.displayCutout),
    chat: @Composable () -> Unit = {},
) {
    val stream = state.stream ?: return
    BackHandler(isActive) { onIntent(WatchIntent.Close) }
    BoxWithConstraints(modifier.fillMaxSize().background(Tokens.color.background)) {
        // From the size of the page itself, so that everything turns in the same frame as the window.
        if (constraints.maxWidth > constraints.maxHeight) {
            if (isActive) FullScreen()
            Picture(state, onIntent, hasPicture, isOnItsWay, Modifier.fillMaxSize().then(videoModifier)) {
                SidewaysPicture(stream, state, onIntent, onTurn = { onTurn(Way.UPRIGHT) }, now)
            }
        } else {
            Column {
                Box(Modifier.windowInsetsTopHeight(insets))
                val picture = Modifier.fillMaxWidth().aspectRatio(WIDE).then(videoModifier)
                Picture(state, onIntent, hasPicture, isOnItsWay, picture) {
                    UprightPicture(stream, state, onIntent, onTurn = { onTurn(Way.SIDEWAYS) }, now)
                }
                ChannelBar(stream, live = state.view != WatchView.WONT_PLAY && state.view != WatchView.ENDED)
                Box(Modifier.fillMaxWidth().height(1.dp).background(Tokens.color.surfaceHigh))
                Box(Modifier.fillMaxWidth().weight(1f)) { chat() }
            }
        }
    }
}

/** Names for tests to find parts of the page by. */
internal object WatchTags {
    const val BLANK = "blank"
    const val PREVIEW = "preview"
}

/** The place of the picture with [over] on it. A tap shows or hides the controls, a swipe down leaves. */
@Composable
private fun Picture(
    state: WatchUiState,
    onIntent: (WatchIntent) -> Unit,
    hasPicture: Boolean,
    isOnItsWay: () -> Boolean,
    modifier: Modifier = Modifier,
    over: @Composable BoxScope.() -> Unit,
) {
    val send by rememberUpdatedState(onIntent)
    val name = stringResource(CommonR.string.video)
    val change = stringResource(if (state.controls) R.string.controls_hide else R.string.controls_show)
    Box(
        modifier
            .semantics { isTraversalGroup = true }
            .pointerInput(Unit) { detectTapGestures { send(WatchIntent.Tap) } }
            .pointerInput(Unit) {
                var down = 0f
                detectVerticalDragGestures(
                    onDragStart = { down = 0f },
                    onDragEnd = { if (down > SWIPE.toPx()) send(WatchIntent.Close) },
                ) { _, by -> down += by }
            },
    ) {
        // A screen reader doesn't tap just anywhere, so the picture itself is something it can press.
        Box(
            Modifier.matchParentSize().semantics {
                traversalIndex = -1f
                contentDescription = name
                if (state.view == WatchView.PLAYING) {
                    onClick(change) {
                        send(WatchIntent.Tap)
                        true
                    }
                }
            },
        )
        Backdrop(state, hasPicture, Modifier.graphicsLayer { alpha = if (isOnItsWay()) 0f else 1f })
        OnVideo { over() }
    }
}

/** How far text over the video grows with the system's. The picture doesn't grow, so there is only so much room. */
private const val LARGEST_TEXT = 1.35f

/** For what lies on the video: dark in the light theme as well, and with a limit on how large its text gets. */
@Composable
private fun OnVideo(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val limited =
        if (density.fontScale > LARGEST_TEXT) Density(density.density, LARGEST_TEXT) else density
    CompositionLocalProvider(LocalDensity provides limited) { LurkTheme(light = false, content) }
}

/**
 * What stands in for the video: black until its first picture, and on that the preview the list showed. It is back for
 * a stream that won't play or is over. While reconnecting the last picture stays. Without a preview, or while there is
 * none yet, whatever was here before is seen.
 */
@Composable
private fun BoxScope.Backdrop(
    state: WatchUiState,
    hasPicture: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!hasPicture) Box(modifier.matchParentSize().testTag(WatchTags.BLANK).background(Color.Black))
    val over = state.view == WatchView.WONT_PLAY || state.view == WatchView.ENDED
    val stream = state.stream?.takeIf { over || !hasPicture }
    stream?.thumbnailUrl?.let {
        Preview(it, stream.channel, modifier.matchParentSize().testTag(WatchTags.PREVIEW), ContentScale.Fit)
    }
}
