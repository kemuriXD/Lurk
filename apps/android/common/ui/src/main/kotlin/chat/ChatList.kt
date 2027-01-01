package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
) {
    AndroidView(
        factory = { context ->
            ChatListView(context).apply {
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
        modifier = modifier,
        update = { it.show(rows, style) },
        onRelease = { state.view = null },
    )
}
