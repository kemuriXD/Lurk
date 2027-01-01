package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.HypeTrain
import io.github.kemurixd.lurk.core.model.Poll
import io.github.kemurixd.lurk.core.model.Prediction
import kotlin.time.Duration

/** Something that happened in a chat room, from either platform. */
sealed interface ChatEvent {
    /** A chat line or a platform notice such as a sub or a raid. */
    data class Message(
        val message: ChatMessage,
    ) : ChatEvent

    /** One message was deleted by a moderator. */
    data class Removed(
        val messageId: String,
    ) : ChatEvent

    /** A user was timed out or banned; their messages should be cleared. */
    data class UserCleared(
        val userId: String,
    ) : ChatEvent

    /** The whole chat was cleared. */
    data object ChatCleared : ChatEvent

    /** Something that stands above the chat. */
    sealed interface Notice : ChatEvent

    /** A message was pinned by [by]. It stays for [lasts], or until it is taken down when that is null. */
    data class Pinned(
        val message: ChatMessage,
        /** Twitch numbers its pins, so that the same message can be pinned twice. */
        val id: String = message.id,
        val by: String? = null,
        val lasts: Duration? = null,
    ) : Notice

    /** The pin [id] stays for [lasts] from now on. */
    data class PinChanged(
        val id: String,
        val lasts: Duration?,
    ) : Notice

    /** The pin was taken down; [id] is null when the platform does not say which one. */
    data class Unpinned(
        val id: String?,
    ) : Notice

    /** How the poll stands, or null when there is none any more. */
    data class PollChanged(
        val poll: Poll?,
    ) : Notice

    data class PredictionChanged(
        val prediction: Prediction?,
    ) : Notice

    data class TrainChanged(
        val train: HypeTrain?,
    ) : Notice

    /** Room settings changed. Twitch sends only the changed keys on updates, so [values] can be partial. */
    data class RoomState(
        val values: Map<String, String>,
    ) : ChatEvent

    /** The server asked the client to reconnect. */
    data object ReconnectRequested : ChatEvent
}
