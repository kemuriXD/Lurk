package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import io.github.kemurixd.lurk.feature.chat.ChatRow

/** The lines of chat. A list from before Compose, because that one draws text and moving pictures in time. */
@Composable
fun ChatList(
    rows: List<ChatRow>,
    style: ChatStyle,
    modifier: Modifier = Modifier,
    state: ChatListState = rememberChatListState(),
    /** False where nobody can scroll: the line at the top is left out then while it doesn't fit. */
    scrolls: Boolean = true,
    /** Lines are also seen in it while they scroll. */
    padding: PaddingValues = PaddingValues(),
    onTap: (ChatTap) -> Unit = {},
) {
    val tapped by rememberUpdatedState(onTap)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current

    AndroidView(
        factory = { context ->
            ChatListView(context, canBeTapped = scrolls).apply {
                this.onTap = { tapped(it) }
                clipToPadding = false
                state.view = this
                onPlace = { atEnd, unseen ->
                    state.isAtEnd = atEnd
                    state.unseen = unseen
                }
                showsWholeLinesOnly = !scrolls
                isFocusable = scrolls
                isFocusableInTouchMode = false
            }
        },
        // A view isn't kept inside its place by itself, and lines are drawn into its padding.
        modifier = modifier.clipToBounds(),
        update = {
            with(density) {
                it.setPadding(
                    padding.calculateLeftPadding(direction).roundToPx(),
                    padding.calculateTopPadding().roundToPx(),
                    padding.calculateRightPadding(direction).roundToPx(),
                    padding.calculateBottomPadding().roundToPx(),
                )
            }
            it.show(rows, style)
        },
        onRelease = { state.view = null },
    )
}
