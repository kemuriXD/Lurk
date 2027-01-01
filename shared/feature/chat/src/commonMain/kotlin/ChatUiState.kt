package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.ChannelRef

/**
 * The chat of the open stream, ready to draw.
 *
 * [rows] are oldest first, at most 1,000. A row that hasn't changed is the same object as before, and a row keeps its
 * [ChatRow.id] for as long as it is in the list, also when emotes arrive late and its pieces change. The list itself
 * is the same object too when only something beside it has changed.
 */
data class ChatUiState(
    /** Whose chat this is. Null while no stream is open. */
    val channel: ChannelRef? = null,
    val rows: List<ChatRow> = emptyList(),
    /** What stands above the chat, in this order: the pins, a poll, a prediction and a Hype Train. */
    val notices: List<ChatNotice> = emptyList(),
    val connection: ChatConnection = ChatConnection.NONE,
    val rules: ChatRules = ChatRules(),
    /** The picture plays at live. While it is paused or behind, others have already written more than this shows. */
    val atLive: Boolean = false,
    val emotes: ChatEmotes = ChatEmotes(),
)

enum class ChatConnection {
    /** No stream is open. */
    NONE,

    JOINING,
    CONNECTED,

    /** The connection was lost. What was there stays on screen. */
    RECONNECTING,

    /** The channel couldn't be looked up, so there is nothing to show. It goes on trying. */
    CANT_CONNECT,
}

/**
 * Who may write, and how often. [slowSeconds] is the wait between two messages, 0 for none. [followersOnlyMinutes] is
 * how long someone must have followed: 0 means any follower, null that nobody has to.
 */
data class ChatRules(
    val slowSeconds: Int = 0,
    val followersOnlyMinutes: Int? = null,
    val emotesOnly: Boolean = false,
    val subscribersOnly: Boolean = false,
)
