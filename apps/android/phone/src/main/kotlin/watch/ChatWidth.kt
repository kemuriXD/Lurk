package io.github.kemurixd.lurk.android.phone.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import kotlin.math.roundToInt

private val NARROWEST = 240.dp
private val USUAL = 312.dp

/** The picture always keeps more than half the screen. */
private const val WIDEST = 0.45f

/** How wide chat is on a phone held sideways. Read while laying out, so that nothing is built anew while it changes. */
@Stable
internal class ChatWidthState(
    kept: Int?,
    private val screen: Dp,
) {
    private val limits = NARROWEST.value..maxOf(NARROWEST, screen * WIDEST).value
    private var width by mutableFloatStateOf((kept?.toFloat() ?: USUAL.value).coerceIn(limits))

    /** Where the finger is, also beyond a limit. */
    private var wanted = width

    var isHeld by mutableStateOf(false)
        private set

    /** The width it was held at. */
    private var held = width

    val chat: Dp get() = width.dp
    val picture: Dp get() = screen - chat

    /** Where the edge can be taken. It stays while it is held, or the drag would be measured from a moving place. */
    val grip: Dp get() = if (isHeld) screen - held.dp else picture

    fun hold() {
        isHeld = true
        held = width
        wanted = width
    }

    fun letGo() {
        isHeld = false
    }

    /** Makes it wider by [more], and says whether it has come to a limit with that. */
    fun widen(more: Dp): Boolean {
        val before = width
        wanted += more.value
        width = wanted.coerceIn(limits)
        return width != before && (width == limits.start || width == limits.endInclusive)
    }

    val range get() = ProgressBarRangeInfo(width, limits)
}

/** As wide as [width] says by the time it is measured. */
internal fun Modifier.width(width: () -> Dp): Modifier =
    layout { measurable, constraints ->
        val wide = width().roundToPx().coerceAtMost(constraints.maxWidth)
        val placeable = measurable.measure(Constraints.fixed(wide, constraints.maxHeight))
        layout(wide, constraints.maxHeight) { placeable.place(0, 0) }
    }

/** How far a finger may be beside the edge: more over the picture, where nothing else is that near. */
private val OUTSIDE = 16.dp
private val INSIDE = 12.dp

/** The edge of chat. Held, it can be dragged; [onChange] gets the width it is let go at. */
@Composable
internal fun ChatEdge(
    width: ChatWidthState,
    hasHandle: Boolean,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val change by rememberUpdatedState(onChange)
    val touch = LocalHapticFeedback.current
    val name = stringResource(R.string.chat_width)
    val letGo = {
        width.letGo()
        change(width.chat.value.roundToInt())
    }
    Box(modifier.fillMaxSize()) {
        EdgeMarks(width, hasHandle)
        Box(
            Modifier
                .offset { IntOffset((width.grip - OUTSIDE).roundToPx(), 0) }
                .fillMaxHeight()
                .width(OUTSIDE + INSIDE)
                .semantics {
                    contentDescription = name
                    progressBarRangeInfo = width.range
                    setProgress { asked ->
                        width.hold()
                        width.widen((asked - width.chat.value).dp)
                        letGo()
                        true
                    }
                }.pointerInput(width) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            width.hold()
                            touch.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragEnd = letGo,
                        onDragCancel = letGo,
                    ) { _, by ->
                        if (width.widen(-by.x.toDp())) touch.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
        )
    }
}

@Composable
private fun EdgeMarks(
    width: ChatWidthState,
    hasHandle: Boolean,
) {
    Box(Modifier.offset { IntOffset((width.picture - MARKS / 2).roundToPx(), 0) }.fillMaxHeight().width(MARKS)) {
        if (width.isHeld) {
            Mark(Tokens.dark.accent, 3.dp, Modifier.fillMaxHeight())
            Mark(Tokens.dark.accent, 8.dp, Modifier.height(64.dp))
        } else if (hasHandle) {
            Mark(Tokens.dark.textQuiet.copy(alpha = HANDLE_ALPHA), 4.dp, Modifier.height(40.dp))
        }
    }
}

private const val HANDLE_ALPHA = 0.7f
private val MARKS = 8.dp

@Composable
private fun BoxScope.Mark(
    color: Color,
    thickness: Dp,
    modifier: Modifier = Modifier,
) = Box(
    modifier
        .align(Alignment.Center)
        .width(thickness)
        .background(color, RoundedCornerShape(thickness / 2)),
)
