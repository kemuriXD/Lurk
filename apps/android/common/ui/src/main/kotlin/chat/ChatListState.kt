package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Where a [ChatList] stands, and the way back to its end. */
@Stable
class ChatListState {
    /** False while somebody reads further up. */
    var isAtEnd by mutableStateOf(true)
        internal set

    /** Lines that have come since. */
    var unseen by mutableIntStateOf(0)
        internal set

    internal var view: ChatListView? = null

    fun goToEnd() {
        view?.goToEnd()
    }
}

@Composable
fun rememberChatListState(): ChatListState = remember { ChatListState() }
