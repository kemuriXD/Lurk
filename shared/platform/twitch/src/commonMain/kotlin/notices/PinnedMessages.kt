package io.github.kemurixd.lurk.platform.twitch.notices

import io.github.kemurixd.lurk.chat.twitch.twitchEmote
import io.github.kemurixd.lurk.core.model.Badge
import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.ChatUser
import io.github.kemurixd.lurk.core.model.NativeEmoteSpan
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.platform.twitch.assets.objects
import io.github.kemurixd.lurk.platform.twitch.discovery.nonBlank
import io.github.kemurixd.lurk.platform.twitch.discovery.obj
import io.github.kemurixd.lurk.platform.twitch.discovery.text
import kotlinx.serialization.json.JsonObject
import kotlin.time.Instant

/** A pinned message comes in pieces, and [emoteOf] gives the ID of the emote that one is. */
internal fun pinnedMessage(
    message: JsonObject,
    sender: ChatUser?,
    sentAt: Instant?,
    emoteOf: (JsonObject) -> String?,
): ChatMessage? {
    val id = message.nonBlank("id") ?: return null
    val text = StringBuilder()
    val emotes = mutableListOf<NativeEmoteSpan>()
    for (piece in message.obj("content")?.objects("fragments").orEmpty()) {
        val words = piece.text("text").orEmpty()
        emoteOf(
            piece,
        )?.let { emotes += NativeEmoteSpan(text.length, text.length + words.length, twitchEmote(it, words)) }
        text.append(words)
    }
    return ChatMessage(
        id = id,
        platform = Platform.TWITCH,
        channelId = "",
        sender = sender,
        text = text.toString(),
        sentAt = sentAt ?: Instant.fromEpochMilliseconds(0),
        nativeEmotes = emotes,
    )
}

/** Twitch's two interfaces call the same fields differently. */
internal fun personOf(
    person: JsonObject,
    name: String,
    color: String,
    badges: String,
    badgeId: String,
): ChatUser? {
    val id = person.nonBlank("id")
    val login = person.nonBlank("login")
    if (id == null || login == null) return null
    return ChatUser(
        id = id,
        login = login,
        displayName = person.nonBlank(name) ?: login,
        color = person.nonBlank(color),
        badges =
            person.objects(badges).mapNotNull { badge ->
                badge.nonBlank(badgeId)?.let { Badge(it, badge.text("version").orEmpty()) }
            },
    )
}
