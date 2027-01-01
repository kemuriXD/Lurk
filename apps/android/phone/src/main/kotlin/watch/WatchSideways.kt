package io.github.kemurixd.lurk.android.phone.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kemurixd.lurk.android.common.ui.CONTROLS_IN
import io.github.kemurixd.lurk.android.common.ui.CONTROLS_OUT
import io.github.kemurixd.lurk.android.common.ui.Fading
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.SidewaysChat
import io.github.kemurixd.lurk.feature.chat.ChatSettingsIntent
import io.github.kemurixd.lurk.feature.player.WatchView
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Room at the sides for the controls, and more where the camera needs it. */
private val SIDE = 44.dp

/** The middle as well: a white picture would leave nothing to see of the button there. */
private val Shade =
    Brush.verticalGradient(
        0f to black(0.72f),
        0.3f to black(0.48f),
        0.6f to black(0.48f),
        0.74f to black(0.55f),
        0.88f to black(0.66f),
        1f to black(0.74f),
    )
private val TopShade = Brush.verticalGradient(0f to black(0.88f), 0.4f to black(0.7f), 1f to Color.Transparent)

private const val DIM_WAITING = 0.66f
private const val DIM_OVER = 0.82f

/** Room for the controls at the left, where the camera can be. */
private val Left: WindowInsets
    @Composable get() = WindowInsets.displayCutout.union(WindowInsets(left = SIDE)).only(WindowInsetsSides.Left)

private val Sides: WindowInsets
    @Composable get() =
        WindowInsets.displayCutout
            .union(WindowInsets(left = SIDE, right = SIDE))
            .only(WindowInsetsSides.Horizontal)

/** The picture of a phone held sideways, with [chat] beside or over it or hidden. [width] is the whole screen's. */
@Composable
internal fun BoxScope.SidewaysPage(
    page: WatchPage,
    chat: PageChat?,
    width: Dp,
) {
    val settings = chat?.settings
    val place = settings?.sideways ?: SidewaysChat.HIDDEN
    var before by rememberSaveable { mutableStateOf(SidewaysChat.BESIDE) }
    SideEffect { if (place != SidewaysChat.HIDDEN) before = place }
    val put = { to: SidewaysChat -> chat?.onIntent?.invoke(ChatSettingsIntent.SetSideways(to)) }
    val onDoubleTap =
        if (settings == null) null else ({ put(if (place == SidewaysChat.HIDDEN) before else SidewaysChat.HIDDEN) })
    val edge = remember(settings?.sidewaysWidth, width) { ChatWidthState(settings?.sidewaysWidth, width) }
    val free = if (place == SidewaysChat.HIDDEN) Modifier.fillMaxSize() else Modifier.width { edge.picture }

    val isBeside = place == SidewaysChat.BESIDE
    Picture(
        page,
        if (isBeside) free.background(Color.Black) else Modifier.fillMaxSize(),
        videoModifier = if (isBeside) Modifier.windowInsetsPadding(Left) else Modifier,
        onDoubleTap = onDoubleTap?.let { { it() } },
    ) {
        Box(if (isBeside) Modifier.fillMaxSize() else free) {
            SidewaysPicture(page, isAlone = place == SidewaysChat.HIDDEN) {
                if (settings != null) ChatButton(place) { put(it) }
            }
        }
    }
    if (chat != null && place != SidewaysChat.HIDDEN) {
        Chat(page, chat, place, edge, Modifier.align(Alignment.TopEnd))
        ChatEdge(edge, hasHandle = isBeside, { chat.onIntent(ChatSettingsIntent.SetSidewaysWidth(it)) })
    }
}

@Composable
private fun Chat(
    page: WatchPage,
    chat: PageChat,
    place: SidewaysChat,
    width: ChatWidthState,
    modifier: Modifier = Modifier,
) {
    val cutout = WindowInsets.displayCutout.asPaddingValues().calculateRightPadding(LocalLayoutDirection.current)
    val here = modifier.width { width.chat }.testTag(WatchTags.CHAT)
    if (place == SidewaysChat.BESIDE) {
        Box(here.background(Tokens.color.background)) { chat.content(ChatRoom.beside(cutout)) }
        return
    }
    val strength = (chat.settings?.background ?: 0) / WHOLE
    LurkTheme(light = false) {
        Box(here.background(Tokens.color.background.copy(alpha = strength))) {
            chat.content(ChatRoom.over(cutout, hasControls = page.state.controls || !page.state.view.hasControls))
        }
    }
}

private const val WHOLE = 100f

/** Takes chat from beside the picture to over it, then away, then back. */
@Composable
private fun ChatButton(
    place: SidewaysChat,
    onPut: (SidewaysChat) -> Unit,
) {
    val (next, name) =
        when (place) {
            SidewaysChat.BESIDE -> SidewaysChat.OVER to R.string.chat_over
            SidewaysChat.OVER -> SidewaysChat.HIDDEN to CommonR.string.chat_hide
            SidewaysChat.HIDDEN -> SidewaysChat.BESIDE to CommonR.string.chat_show
        }
    VideoButton(R.drawable.ic_chat, name, onClick = { onPut(next) })
}

/** What lies over the picture, in the room that chat leaves. [isAlone] says that there is none. */
@Composable
private fun BoxScope.SidewaysPicture(
    page: WatchPage,
    isAlone: Boolean,
    chatButton: @Composable () -> Unit,
) {
    val state = page.state
    val onIntent = page.onIntent
    val view = state.view
    val sides = if (isAlone) Sides else Left.union(WindowInsets(right = 20.dp))
    if (view.hasControls) {
        Buffering(state)
        Fading(state.controls, CONTROLS_IN, CONTROLS_OUT, Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Shade)) {
                DarkTop()
                val middle = if (isAlone) Modifier else Modifier.windowInsetsPadding(Left)
                PlayPause(state, onIntent, size = 76.dp, middle.align(Alignment.Center))
                SidewaysRows(page, sides, chatButton)
            }
        }
    } else {
        val waiting = view == WatchView.STARTING || view == WatchView.RECONNECTING
        VideoMessage(
            view,
            page.stream.channel.platform,
            onIntent,
            gap = 20.dp,
            dim = if (waiting) DIM_WAITING else DIM_OVER,
        )
        if (waiting) DarkTop()
        SidewaysRows(page, sides, chatButton)
    }
}

@Composable
private fun DarkTop() = Box(Modifier.fillMaxWidth().height(110.dp).background(TopShade))

@Composable
private fun BoxScope.SidewaysRows(
    page: WatchPage,
    sides: WindowInsets,
    chatButton: @Composable () -> Unit,
) {
    val state = page.state
    val onIntent = page.onIntent
    Row(
        Modifier.align(Alignment.TopCenter).windowInsetsPadding(sides).padding(top = 14.dp).fillMaxWidth().semantics {
            isTraversalGroup = true
            traversalIndex = TOP
        },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CloseButton(onIntent, Modifier.padding(top = 8.dp))
        Box(Modifier.weight(1f)) {
            ChannelText(page.stream, live = true, gap = 2.dp, Modifier.widthIn(max = 380.dp), onVideo = true)
        }
        PlayerButtons(Modifier.padding(top = 6.dp))
    }
    BottomRow(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(sides).padding(bottom = 24.dp)) {
        // Nothing runs before the first picture or after the end.
        if (state.view.hasControls || state.view == WatchView.RECONNECTING) {
            LiveTime(page.stream, state, onIntent, TextTokens.Phone.number.copy(fontSize = 15.sp), page.now)
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            chatButton()
            VideoButton(
                R.drawable.ic_fullscreen_exit,
                R.string.full_screen_exit,
                onClick = { page.onTurn(Way.UPRIGHT) },
            )
        }
    }
}
