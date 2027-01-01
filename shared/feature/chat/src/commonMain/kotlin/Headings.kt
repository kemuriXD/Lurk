package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ChatItem
import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.core.model.MessageKind

/** Notices that have a switch of their own or get one: without a highlight they are turned off. */
private val SWITCHED_NOTICES =
    setOf("sub", "resub", "subgift", "submysterygift", "announcement", "viewermilestone", "modiversary")

/** Headings that say the same for everybody. */
private val FIXED_HEADINGS =
    mapOf(
        HighlightType.TWITCH_ANNOUNCEMENT to "Announcement",
        HighlightType.CHANNEL_POINTS_HIGHLIGHT to "Highlighted message",
        HighlightType.MESSAGE_EFFECT to "Message effect",
        HighlightType.GIGANTIFIED_EMOTE to "Giant emote",
        HighlightType.FIRST_MESSAGE to "First message",
        HighlightType.SUB_ONLY_MODE to "Sent while only subscribers could write",
        HighlightType.KICK_PINNED to "Pinned message",
    )

/** What happened, for the line above a message. Null for an ordinary one, and for a type that is turned off. */
internal fun headingOf(item: ChatItem): String? {
    val message = item.message
    val name = message.sender?.displayName ?: "Someone"
    return when (val type = item.highlight?.type) {
        null -> otherNotice(message, name)
        HighlightType.TWITCH_SUB -> twitchSub(message, name)
        HighlightType.KICK_SUB -> kickSub(message, name)
        HighlightType.KICKS_GIFT -> "$name sent ${message.tags["gift_amount"]?.let { "$it " }.orEmpty()}Kicks"
        HighlightType.KICK_HOST -> kickHost(message, name)
        HighlightType.KICK_REWARD -> "$name redeemed ${message.tags["reward_title"] ?: "a reward"}"
        HighlightType.TWITCH_CHEER -> "$name cheered ${counted(message.bits, "bit")}"
        HighlightType.MENTION -> "$name mentioned you"
        else -> FIXED_HEADINGS[type]
    }
}

private fun otherNotice(
    message: ChatMessage,
    name: String,
): String? {
    val type = message.tags["msg-id"]
    return when {
        message.kind != MessageKind.TWITCH_USER_NOTICE || type in SWITCHED_NOTICES -> null
        type == "raid" -> "$name is raiding${withViewers(message.tags["msg-param-viewerCount"])}"
        else -> message.systemText
    }
}

private fun twitchSub(
    message: ChatMessage,
    name: String,
): String =
    when (message.tags["msg-id"]) {
        "submysterygift" -> {
            "$name gifted ${counted(message.tags["msg-param-mass-gift-count"]?.toIntOrNull() ?: 1, "sub")}"
        }

        "subgift" -> {
            gifted(name, listOfNotNull(message.tags["msg-param-recipient-display-name"]))
        }

        else -> {
            subscribed(name, message.tags["msg-param-cumulative-months"])
        }
    }

private fun kickSub(
    message: ChatMessage,
    name: String,
): String =
    if (message.kind == MessageKind.KICK_SUBSCRIPTION) {
        subscribed(name, message.tags["months"])
    } else {
        gifted(name, giftedTo(message))
    }

/** Who got the subs of a Kick gift, which its two events call differently. */
internal fun giftedTo(message: ChatMessage): List<String> =
    (message.tags["gifted_usernames"] ?: message.tags["usernames"]).orEmpty().split(',').filter { it.isNotBlank() }

private fun kickHost(
    message: ChatMessage,
    name: String,
): String {
    val viewers = message.tags["number_viewers"]
    return if (viewers == null) "Chat is moving to $name" else "$name is hosting${withViewers(viewers)}"
}

private fun subscribed(
    name: String,
    months: String?,
): String {
    val count = months?.toIntOrNull() ?: 1
    return if (count > 1) "$name subscribed for $count months" else "$name subscribed"
}

private fun gifted(
    name: String,
    to: List<String>,
): String =
    when (to.size) {
        0 -> "$name gifted a sub"
        1 -> "$name gifted a sub to ${to[0]}"
        2 -> "$name gifted subs to ${to[0]} and ${to[1]}"
        else -> "$name gifted subs to ${to[0]} and ${to.size - 1} others"
    }

private fun withViewers(count: String?): String =
    count
        ?.toIntOrNull()
        ?.let {
            " with ${counted(it, "viewer")}"
        }.orEmpty()

private fun counted(
    count: Int,
    what: String,
): String = if (count == 1) "1 $what" else "$count ${what}s"
