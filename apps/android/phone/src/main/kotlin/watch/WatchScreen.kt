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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kemurixd.lurk.android.common.app.ShownChat
import io.github.kemurixd.lurk.android.common.ui.chat.rememberChatListState
import io.github.kemurixd.lurk.android.common.ui.images.Preview
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.android.phone.chat.ChatPanels
import io.github.kemurixd.lurk.android.phone.chat.NoteBar
import io.github.kemurixd.lurk.android.phone.chat.PanelAtTheSide
import io.github.kemurixd.lurk.android.phone.chat.PanelSheet
import io.github.kemurixd.lurk.android.phone.chat.PanelSubject
import io.github.kemurixd.lurk.android.phone.chat.rememberChatPanels
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.SidewaysChat
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.chat.ChatIntent
import io.github.kemurixd.lurk.feature.player.WatchIntent
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import kotlin.time.Instant
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val WIDE = 16f / 9f

/** How far a swipe has to go to count, so that a tap with a restless finger doesn't leave the stream. */
private val SWIPE = 40.dp

/** What was just done with chat, on a phone held sideways. */
private val NOTE = 372.dp

/**
 * One stream: the picture with the channel under it, or the picture alone once the phone is turned. [onTurn]
 * asks for the phone to be turned. [hasPicture] says whether the stream has shown one since it was opened.
 * [videoModifier] goes on the place for the picture. [insets] are the parts at the top of an upright phone that the
 * system draws on, also while it has hidden what it X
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
    chat: ShownChat? = null,
) {
    val stream = state.stream ?: return
    BackHandler(isActive) { onIntent(WatchIntent.Close) }
    BoxWithConstraints(modifier.fillMaxSize().background(Tokens.color.background)) {
        // From the size of the page itself, so that everything turns in the same frame as the window.
        val isSideways = constraints.maxWidth > constraints.maxHeight
        val settings = chat?.settings?.collectAsStateWithLifecycle()?.value
        val isHidden = settings == null || (isSideways && settings.sideways == SidewaysChat.HIDDEN)
        // Read further in, so that new lines leave the page alone. A phone that turns stays connected.
        val lines = if (isHidden) null else chat?.state?.collectAsStateWithLifecycle()
        val list = rememberChatListState()
        val panels = rememberChatPanels(stream.channel, chat?.onIntent ?: {})
        val shown =
            chat?.let {
                PageChat(settings, chat.onIntent) { room ->
                    if (lines != null && settings != null) {
                        PhoneChat(lines.value, settings, panels, now, list = list, room = room)
                    }
                }
            }
        val page = WatchPage(stream, state, onIntent, onTurn, hasPicture, isOnItsWay, now, videoModifier)
        if (isSideways) {
            if (isActive) FullScreen()
            SidewaysPage(page, shown, maxWidth)
        } else {
            UprightPage(page, shown, insets)
        }
        if (chat != null && settings != null && isActive) {
            val subject =
                PanelSubject(stream, settings, now) { chat.person.collectAsStateWithLifecycle().value }
            Panels(panels, subject, isSideways)
        }
    }
}

/** What is open over chat, or was just done with it. */
@Composable
private fun BoxScope.Panels(
    panels: ChatPanels,
    subject: PanelSubject,
    isSideways: Boolean,
) {
    if (isSideways) {
        PanelAtTheSide(panels, subject, isOver = subject.settings.sideways == SidewaysChat.OVER)
        NoteBar(panels, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).width(NOTE))
    } else {
        PanelSheet(panels, subject)
    }
}

/** What the page shows, for each way the phone can be held. */
@Immutable
internal class WatchPage(
    val stream: Stream,
    val state: WatchUiState,
    val onIntent: (WatchIntent) -> Unit,
    val onTurn: (Way) -> Unit,
    val hasPicture: Boolean,
    val isOnItsWay: () -> Boolean,
    val now: () -> Instant,
    val videoModifier: Modifier,
)

/** Chat for a place on the page. [settings] are null until they are known. */
@Immutable
internal class PageChat(
    val settings: ChatSettings?,
    val onIntent: (ChatIntent) -> Unit,
    val content: @Composable (ChatRoom) -> Unit,
)

@Composable
private fun UprightPage(
    page: WatchPage,
    chat: PageChat?,
    insets: WindowInsets,
) = Column {
    val view = page.state.view
    Box(Modifier.windowInsetsTopHeight(insets))
    Picture(page, Modifier.fillMaxWidth().aspectRatio(WIDE)) {
        UprightPicture(page.stream, page.state, page.onIntent, onTurn = { page.onTurn(Way.SIDEWAYS) }, page.now)
    }
    ChannelBar(page.stream, live = view != WatchView.WONT_PLAY && view != WatchView.ENDED)
    Box(Modifier.fillMaxWidth().height(1.dp).background(Tokens.color.surfaceHigh))
    Box(Modifier.fillMaxWidth().weight(1f)) { chat?.content?.invoke(ChatRoom.Under) }
}

/** Names for tests to find parts of the page by. */
internal object WatchTags {
    const val BLANK = "blank"
    const val PREVIEW = "preview"
    const val CHAT = "chat"
}

/**
 * The place of the picture with [over] on it. A tap shows or hides the controls, two taps do [onDoubleTap], a swipe
 * down leaves. The video itself may have less room, with [videoModifier].
 */
@Composable
internal fun Picture(
    page: WatchPage,
    modifier: Modifier = Modifier,
    videoModifier: Modifier = Modifier,
    onDoubleTap: (() -> Unit)? = null,
    over: @Composable BoxScope.() -> Unit,
) {
    val state = page.state
    val send by rememberUpdatedState(page.onIntent)
    val twice by rememberUpdatedState(onDoubleTap)
    val name = stringResource(CommonR.string.video)
    val change = stringResource(if (state.controls) R.string.controls_hide else R.string.controls_show)
    Box(
        modifier
            .semantics { isTraversalGroup = true }
            // Where two taps mean something, one has to wait for the other.
            .pointerInput(onDoubleTap == null) {
                detectTapGestures(
                    onDoubleTap = if (twice == null) null else ({ twice?.invoke() }),
                ) { send(WatchIntent.Tap) }
            }.pointerInput(Unit) {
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
        Box(Modifier.matchParentSize().then(videoModifier).then(page.videoModifier)) {
            Backdrop(state, page.hasPicture, Modifier.graphicsLayer { alpha = if (page.isOnItsWay()) 0f else 1f })
        }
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
