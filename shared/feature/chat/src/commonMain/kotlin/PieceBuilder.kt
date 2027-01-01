package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ChatItem
import io.github.kemurixd.lurk.core.model.Emote
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.FfzEffect
import io.github.kemurixd.lurk.core.model.MessagePart

/** The side of an emote whose provider doesn't say: that of Twitch's and Kick's own. */
private const val USUAL_EMOTE_SIZE = 28

/** Twitch's cheermotes are asked for at twice their size. */
private const val CHEERMOTE_SCALE = 2

/** Turns the parts of a message into the pieces that are drawn. */
internal class PieceBuilder(
    private val selfLogin: String?,
) {
    fun of(
        item: ChatItem,
        pictures: ChannelPictures,
    ): List<ChatPiece> {
        val pieces = ArrayList<ChatPiece>(item.parts.size)

        fun text(text: String) {
            val last = pieces.lastOrNull()
            if (last is ChatPiece.Text) {
                pieces[pieces.lastIndex] = ChatPiece.Text(last.text + text)
            } else {
                pieces +=
                    ChatPiece.Text(text)
            }
        }
        for (part in withoutRepliedName(item)) {
            when (part) {
                is MessagePart.Text -> text(part.text)
                is MessagePart.Emoji -> text(part.text)
                is MessagePart.Mention -> pieces += mention(part)
                is MessagePart.Link -> pieces += ChatPiece.Link(part.source, part.url)
                is MessagePart.EmotePart -> pieces += emote(part.emote, part.overlays, part.effects)
                is MessagePart.Cheer -> pieces += cheer(part, pictures)
            }
        }
        return pieces
    }

    /** Twitch starts a reply with the name of who it answers, which the line above already says. */
    private fun withoutRepliedName(item: ChatItem): List<MessagePart> {
        val parent = item.message.reply?.parentLogin
        val first = item.parts.firstOrNull() as? MessagePart.Mention
        return if (parent != null && first?.login.equals(parent, ignoreCase = true)) {
            val next = (item.parts.getOrNull(1) as? MessagePart.Text)?.text?.trimStart(' ')
            val text = next?.takeIf { it.isNotEmpty() }?.let { MessagePart.Text(it) }
            listOfNotNull(text) + item.parts.drop(if (next == null) 1 else 2)
        } else {
            item.parts
        }
    }

    private fun mention(part: MessagePart.Mention) =
        ChatPiece.Mention(part.source, part.login, isSelf = part.login.equals(selfLogin, ignoreCase = true))

    private fun emote(
        emote: Emote,
        overlays: List<Emote> = emptyList(),
        effects: Set<FfzEffect> = emptySet(),
    ): ChatPiece.Emote =
        ChatPiece.Emote(
            id = emote.id,
            name = emote.name,
            provider = emote.provider,
            scope = emote.scope,
            picture = ChatPicture(emote.width ?: USUAL_EMOTE_SIZE, emote.height ?: USUAL_EMOTE_SIZE, emote.images),
            animated = emote.animated,
            overlays = overlays.map { emote(it) },
            effects = effects,
            flagged = emote.isSexual || emote.isEdgy,
            flashing = emote.isEpilepsy,
            unlisted = !emote.listed,
        )

    private fun cheer(
        part: MessagePart.Cheer,
        pictures: ChannelPictures,
    ): ChatPiece.Cheer {
        val tier =
            pictures.cheermotes
                .firstOrNull { it.prefix.equals(part.prefix, ignoreCase = true) }
                ?.tiers
                ?.filter { it.minBits <= part.bits }
                ?.maxByOrNull { it.minBits }
        val picture =
            tier?.let {
                ChatPicture(USUAL_EMOTE_SIZE, USUAL_EMOTE_SIZE, listOf(EmoteImage(CHEERMOTE_SCALE, it.imageUrl)))
            }
        return ChatPiece.Cheer(part.source, part.bits, picture, tier?.color?.let { NameColors.of(it, part.prefix) })
    }
}
