package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.HypeTrain
import io.github.kemurixd.lurk.core.model.MessagePart
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Poll
import io.github.kemurixd.lurk.core.model.Prediction
import kotlin.time.Instant

/** The channel a [ChatSession] is joined to. Kick logins are lowercase. */
data class ChatChannel(
    val platform: Platform,
    val channelId: String,
    val login: String,
    /** See [io.github.kemurixd.lurk.core.model.Channel.userId]. */
    val userId: String? = null,
)

/**
 * A message ready to render. [emoteGeneration] is the [io.github.kemurixd.lurk.emotes.EmoteSnapshot.generation]
 * that [parts] were tokenized with. [deleted] marks a message a moderator removed.
 */
data class ChatItem(
    val message: ChatMessage,
    val parts: List<MessagePart>,
    val highlight: Highlight?,
    val deleted: Boolean = false,
    val emoteGeneration: Int,
)

enum class ConnectionState {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

/**
 * Who may write in a room, and how often. [slowSeconds] is the wait between two messages, 0 for none.
 * [followersOnlyMinutes] is how long someone must have followed: 0 means any follower, null that nobody has to.
 */
data class RoomRules(
    val slowSeconds: Int = 0,
    val followersOnlyMinutes: Int? = null,
    val emotesOnly: Boolean = false,
    val subscribersOnly: Boolean = false,
)

/** A pinned message. [by] is who pinned it. It stays until it is taken down when [endsAt] is null. */
data class Pin(
    val id: String,
    val item: ChatItem,
    val by: String? = null,
    val endsAt: Instant? = null,
)

/** What stands above the chat. [paid] are the messages somebody paid for to stay, newest last. */
data class StandingNotices(
    val pin: Pin? = null,
    val paid: List<Pin> = emptyList(),
    val poll: Poll? = null,
    val prediction: Prediction? = null,
    val train: HypeTrain? = null,
)

/** An immutable view of a chat room: the buffered [items], oldest first, the [notices] above them and the connection. */
data class ChatSnapshot(
    val items: List<ChatItem>,
    val notices: StandingNotices,
    val connection: ConnectionState,
    val room: RoomRules = RoomRules(),
)
