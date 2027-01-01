package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.chat.kick.KickContent
import io.github.kemurixd.lurk.chat.twitch.IrcParser
import io.github.kemurixd.lurk.chat.twitch.TwitchEventMapper
import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.Platform
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One person in one channel, both by the number that [platform] knows a person by. */
data class ArchiveSubject(
    val platform: Platform,
    val channelId: String,
    val personId: String,
)

/** [received] counts all that the archive sent, also what is not in [messages]. */
data class ArchivePage(
    val messages: List<ChatMessage>,
    val received: Int,
)

/**
 * Parses what a chat archive in the format of rustlog answers: `{"messages": [{"raw": "<irc line>", …}, …]}`. Kick's
 * archive writes the same lines, with Kick's numbers.
 */
object ArchiveParser {
    /** Only what is really from [subject], in the order it came. Null when [body] isn't such an answer. */
    fun parse(
        body: String,
        subject: ArchiveSubject,
    ): ArchivePage? {
        val root =
            try {
                Json.parseToJsonElement(body) as? JsonObject
            } catch (_: SerializationException) {
                null
            }
        val all = root?.get("messages") as? JsonArray ?: return null
        val messages =
            all.mapNotNull { entry ->
                val line = ((entry as? JsonObject)?.get("raw") as? JsonPrimitive)?.takeIf { it.isString }?.content
                val event = line?.let(IrcParser::parse)?.let(TwitchEventMapper::map)
                (event as? ChatEvent.Message)?.message?.takeIf { it.isFrom(subject) }?.on(subject.platform)
            }
        return ArchivePage(messages, all.size)
    }

    private fun ChatMessage.isFrom(subject: ArchiveSubject) =
        channelId == subject.channelId && sender?.id == subject.personId

    private fun ChatMessage.on(platform: Platform): ChatMessage =
        when (platform) {
            Platform.TWITCH -> {
                copy(historical = true)
            }

            Platform.KICK -> {
                copy(
                    platform = platform,
                    nativeEmotes = nativeEmotes.map { it.copy(emote = KickContent.emote(it.emote.id, it.emote.name)) },
                    historical = true,
                )
            }
        }
}
