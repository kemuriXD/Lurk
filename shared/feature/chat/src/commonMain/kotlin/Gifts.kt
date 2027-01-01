package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.MessageKind

/**
 * What names the gift that [message] tells of, or null for anything else. The services tell of one gift more than
 * once: Kick in two events, Twitch in one for the whole gift and one for everybody who got something.
 */
internal fun giftOf(message: ChatMessage): String? =
    when {
        message.kind == MessageKind.KICK_GIFTED_SUBS || message.kind == MessageKind.KICK_LUCKY_GIFTEES -> {
            "${message.sender?.login}:${giftedTo(message)}"
        }

        noticeOf(message) == "submysterygift" || noticeOf(message) == "subgift" -> {
            message.tags["msg-param-community-gift-id"]
        }

        else -> {
            null
        }
    }

/** This one tells of the whole gift, so the others that do needn't be shown. */
internal fun isWholeGift(message: ChatMessage): Boolean =
    message.kind == MessageKind.KICK_GIFTED_SUBS || noticeOf(message) == "submysterygift"

/** What Twitch calls it, also when it happened in another channel of a shared chat. */
internal fun noticeOf(message: ChatMessage): String? =
    message.tags["msg-id"]?.let { if (it == "sharedchatnotice") message.tags["source-msg-id"] else it }
