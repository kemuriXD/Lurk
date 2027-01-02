package io.github.kemurixd.lurk.android.tv.watch

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.CONTROLS_IN
import io.github.kemurixd.lurk.android.common.ui.CONTROLS_OUT
import io.github.kemurixd.lurk.android.common.ui.Fading
import io.github.kemurixd.lurk.android.common.ui.Spinner
import io.github.kemurixd.lurk.android.common.ui.images.Preview
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/**
 * One stream over the whole screen. [onLeave] is called when the viewer goes back to the lists; the stream has been
 * told to close by then. [hasPicture] says whether it has shown one since it was opened. [videoModifier] goes on the
 * place for the picture.
 *
 * [chat] is over the picture or beside it while it [hasChat], which the viewer changes with a button: [onChat]. Where
 * it is, and the rest of its settings, is up to [chatRemote].
 *
 * Unless it [isActive] it is on the way back to the lists, and the keys are theirs. While the preview [isOnItsWay] the
 * page has nothing in the place of the video.
 *
 * As in the lists, the whole page is the one thing with the system's focus, and [WatchRemote] says what the viewer
 * sees focused.
 */
@Composable
internal fun TvWatch(
    state: WatchUiState,
    onIntent: (WatchIntent) -> Unit,
    onLeave: () -> Unit,
    hasPicture: Boolean,
    now: () -> Instant,
    modifier: Modifier = Modifier,
    videoModifier: Modifier = Modifier,
    isActive: Boolean = true,
    isOnItsWay: () -> Boolean = { false },
    hasChat: Boolean = false,
    onChat: () -> Unit = {},
    chatRemote: ChatRemote = remember { ChatRemote(mutableStateOf(ChatSettings())) },
    chat: @Composable (WatchRemote) -> Unit = {},
) {
    val send by rememberUpdatedState(onIntent)
    val turnChat by rememberUpdatedState(onChat)
    val remote = remember { WatchRemote(state, chatRemote, onChat = { turnChat() }) { send(it) } }
    // The message of a stream that is over takes the whole screen.
    val showsChat = hasChat && !state.view.isOver
    SideEffect {
        remote.show(state)
        chatRemote.show(showsChat, state)
    }
    val focus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    // The system may take the focus away, for example with a window of its own.
    LaunchedEffect(hasFocus, isActive) { if (!hasFocus && isActive) focus.requestFocus() }
    BackHandler(isActive) {
        if (!chatRemote.goBack() && !remote.goBack()) {
            onIntent(WatchIntent.Close)
            onLeave()
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onFocusChanged { hasFocus = it.isFocused }
            .onKeyEvent { chatRemote.on(it) || remote.on(it) }
            .focusTarget(),
    ) {
        // The tiles need the whole page.
        val beside = chatRemote.settings.picture().takeIf { showsChat && !remote.state.switching }
        val name = stringResource(CommonR.string.video)
        PictureRoom(beside, isOnItsWay) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(videoModifier)
                    .watchSpot(WatchSpot.Picture, remote)
                    .semantics { contentDescription = name },
            )
            Backdrop(remote.state, hasPicture, Modifier.graphicsLayer { alpha = if (isOnItsWay()) 0f else 1f })
        }
        val around = if (showsChat) chatRemote.settings.around(remote.state.buttonsWidth) else Around()
        remote.state.stream?.let { OnPicture(it, remote, chatRemote, around, beside, now) }
        Fading(showsChat, CONTROLS_IN, CONTROLS_OUT) {
            OutOfTheWay(around, remote, isOnItsWay) { chat(remote) }
        }
        ChatMenu(chatRemote)
    }
}

/** The place for the picture: the whole page, or [beside] chat with black above and below it. */
@Composable
private fun BoxScope.PictureRoom(
    beside: ChatFrame?,
    isOnItsWay: () -> Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    if (beside != null) Box(Modifier.matchParentSize().drawBehind { if (!isOnItsWay()) drawRect(Color.Black) })
    Box(beside?.let { Modifier.at(it) } ?: Modifier.fillMaxSize(), content = content)
}

/** Chat goes up for the controls, or away where there is no room for both. */
@Composable
private fun OutOfTheWay(
    around: Around,
    remote: WatchRemote,
    isOnItsWay: () -> Boolean,
    chat: @Composable () -> Unit,
) {
    val up by animateFloatAsState(if (remote.hasControls) around.chatUp else 0f, label = "chat out of the way")
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            // The tiles need the room that chat is in, but not for long enough to leave it.
            val isHidden = remote.state.switching || (remote.hasControls && around.hidesChat)
            alpha = if (isOnItsWay() || isHidden) 0f else 1f
            translationY = -up.dp.toPx()
        },
    ) { chat() }
}

/** How wide the buttons get with the longest of their names, which one more of them adds to. */
private val WatchUiState.buttonsWidth: Float get() = if (backToLive) WITH_BACK_TO_LIVE else BUTTONS_WIDTH

private const val BUTTONS_WIDTH = 490f
private const val WITH_BACK_TO_LIVE = 640f

internal fun Modifier.at(frame: ChatFrame): Modifier =
    offset(frame.x.dp, frame.y.dp).size(frame.width.dp, frame.height.dp)

/** Names for tests to find parts of the page by. */
internal object TvWatchTags {
    const val PREVIEW = "preview"
    const val CHAT = "chat box"
}

/**
 * What stands in for the video: black until its first picture, and on that the preview the lists showed. It is back
 * for a stream that won't play or is over. While reconnecting the last picture stays.
 */
@Composable
private fun BoxScope.Backdrop(
    state: WatchUiState,
    hasPicture: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!hasPicture) Box(modifier.matchParentSize().background(Color.Black))
    val stream = state.stream?.takeIf { state.view.isOver || !hasPicture }
    stream?.thumbnailUrl?.let {
        Preview(it, stream.channel, modifier.matchParentSize().testTag(TvWatchTags.PREVIEW), ContentScale.Fit)
    }
}

@Composable
private fun BoxScope.OnPicture(
    stream: Stream,
    remote: WatchRemote,
    chat: ChatRemote,
    around: Around,
    beside: ChatFrame?,
    now: () -> Instant,
) {
    val state = remote.state
    // As high as the page, but no wider than the picture.
    val room = if (beside == null) Modifier.matchParentSize() else Modifier.width(beside.width.dp).fillMaxHeight()
    if (!state.view.hasControls) {
        Box(room) { TvWatchMessage(stream.channel.platform, remote) }
        return
    }
    if (state.buffering) Box(room) { TvVideoSpinner(Modifier.align(Alignment.Center)) }
    Fading(
        // The tiles come and go in the place of the buttons, with everything else left standing.
        (state.controls && chat.page == null) || state.switching,
        CONTROLS_IN,
        CONTROLS_OUT,
        Modifier.matchParentSize(),
    ) {
        // Above and below a smaller picture there is black, which needs no shade.
        Box(if (beside == null) Modifier.fillMaxSize().drawBehind(DrawScope::shades) else Modifier.fillMaxSize()) {
            val channelAt = if (state.switching) PAGE_START else around.channel
            val channelTop = if (beside == null) 30.dp else 22.dp
            TvWatchChannel(stream, Modifier.padding(start = channelAt.dp, top = channelTop))
            // Chat is in its place.
            if (!chat.isShown || state.switching) {
                TvWatchTime(stream, state.live, now, Modifier.align(Alignment.TopEnd).padding(top = 44.dp, end = 48.dp))
            }
            if (state.switching) {
                SwitchTiles(remote)
            } else {
                val top = if (beside == null) 462.dp else 471.dp
                TvControls(remote, chat.isShown, { chat.open() }, Modifier.offset(around.controls.dp, top))
            }
        }
    }
}

@Composable
internal fun TvVideoSpinner(modifier: Modifier = Modifier) {
    val said = stringResource(CommonR.string.loading)
    Spinner(modifier.semantics { contentDescription = said }.size(48.dp).padding(6.dp), stroke = 2.2.dp)
}

private val Shade = Color(0xFF050607)
private val TOP_SHADE = 190.dp
private val BOTTOM_SHADE = 190.dp
private val SIDE_SHADE = 110.dp

// Dark enough that text can be read over a white picture, and in small steps, so that no edge is seen.
private val TopShade =
    arrayOf(
        0f to shade(0.86f),
        49 / 190f to shade(0.785f),
        79 / 190f to shade(0.65f),
        106 / 190f to shade(0.45f),
        146 / 190f to shade(0.2f),
        1f to shade(0f),
    )
private val BottomShade =
    arrayOf(
        0f to shade(0f),
        19 / 190f to shade(0.12f),
        51 / 190f to shade(0.38f),
        76 / 190f to shade(0.572f),
        118 / 190f to shade(0.75f),
        1f to shade(0.9f),
    )
private val SideShade = arrayOf(0f to shade(0.5f), 1f to shade(0f))

private fun shade(alpha: Float): Color = Shade.copy(alpha = alpha)

/** Makes what stands on the picture readable: darker towards every edge, with the middle left as it is. */
private fun DrawScope.shades() {
    upright(TopShade, from = 0f, height = TOP_SHADE)
    upright(BottomShade, from = size.height - BOTTOM_SHADE.toPx(), height = BOTTOM_SHADE)
    val side = Size(SIDE_SHADE.toPx(), size.height)
    drawRect(Brush.horizontalGradient(*SideShade, endX = side.width), size = side)
    drawRect(
        Brush.horizontalGradient(*SideShade, startX = size.width, endX = size.width - side.width),
        topLeft = Offset(size.width - side.width, 0f),
        size = side,
    )
}

private fun DrawScope.upright(
    shade: Array<Pair<Float, Color>>,
    from: Float,
    height: Dp,
) = drawRect(
    Brush.verticalGradient(*shade, startY = from, endY = from + height.toPx()),
    topLeft = Offset(0f, from),
    size = Size(size.width, height.toPx()),
)
