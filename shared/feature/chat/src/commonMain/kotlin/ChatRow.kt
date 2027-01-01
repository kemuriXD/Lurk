package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.FfzEffect
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.core.model.Paint
import kotlin.time.Instant

/**
 * One line of chat, final: nothing is left to look up, parse or work out while drawing.
 *
 * [heading] is the line above the message that says what happened ("pinto subscribed for 12 months"). A notice without
 * a message of its own has only that, and no [pieces]. [highlight] is set when the line is to stand out.
 */
data class ChatRow(
    val id: String,
    val kind: ChatRowKind,
    /** When it was written, or null when the service doesn't say. */
    val sentAt: Instant?,
    val author: ChatAuthor?,
    val pieces: List<ChatPiece>,
    val heading: String? = null,
    val highlight: HighlightType? = null,
    val reply: ChatReply? = null,
    /** A moderator removed it, or its author. It has no [pieces] any more. */
    val deleted: Boolean = false,
    /** Written with /me: the message takes the colour of the name. */
    val action: Boolean = false,
) {
    /** What "Turn off this type" turns off, with a [ChatSettingsIntent.SetHighlight]. Null when nothing does. */
    val switch: ChatHighlight? get() = highlight?.let(::switchOf)
}

enum class ChatRowKind {
    MESSAGE,

    /** A quiet line about the chat itself. [ChatRow.heading] is all of it. */
    LINE,
}

data class ChatAuthor(
    val id: String,
    val login: String,
    val name: String,
    val color: ChatColor,
    val badges: List<ChatBadge> = emptyList(),
    /** The pattern 7TV draws the name with, in place of [color]. */
    val paint: Paint? = null,
    /** Where their own channel is found. On Kick it can differ from [login]. */
    val channelLogin: String = login,
)

/** One colour for each theme, both readable on it, as 0xAARRGGBB. */
data class ChatColor(
    val onDark: Int,
    val onLight: Int,
)

/**
 * [id] is the service's name for it, such as "moderator" or "subscriber". Kick sends no picture for most of its own,
 * and the channel's pictures come a moment after the first messages: [picture] is null then.
 */
data class ChatBadge(
    val id: String,
    val title: String?,
    val picture: ChatPicture?,
)

/** What a message answers, for the small line above it. */
data class ChatReply(
    val name: String?,
    val text: String?,
)

/**
 * [width] and [height] are for a screen of density 1 and normal text. [images] are the same picture, smallest first.
 */
data class ChatPicture(
    val width: Int,
    val height: Int,
    val images: List<EmoteImage>,
)

/** A piece of a message, in reading order. Spaces are part of the text around them. */
sealed interface ChatPiece {
    /** Words and emoji. */
    data class Text(
        val text: String,
    ) : ChatPiece

    /** A name with its @. [isSelf] is the signed-in person's own. */
    data class Mention(
        val text: String,
        val login: String,
        val isSelf: Boolean,
    ) : ChatPiece

    data class Link(
        val text: String,
        val url: String,
    ) : ChatPiece

    /** [overlays] are drawn on top of it, in order, each centred. */
    data class Emote(
        val id: String,
        val name: String,
        val provider: EmoteProvider,
        val scope: EmoteScope,
        val picture: ChatPicture,
        val animated: Boolean = false,
        val overlays: List<Emote> = emptyList(),
        val effects: Set<FfzEffect> = emptySet(),
        /** Marked as sexual or edgy by 7TV: blurred until it is asked for, unless the viewer chose otherwise. */
        val flagged: Boolean = false,
        /** Marked as flashing by 7TV: kept still until it is asked for. */
        val flashing: Boolean = false,
        /** Left out of 7TV's public list. */
        val unlisted: Boolean = false,
    ) : ChatPiece

    /** Bits. [picture] is null until the channel's pictures are there. */
    data class Cheer(
        val text: String,
        val bits: Int,
        val picture: ChatPicture?,
        val color: ChatColor?,
    ) : ChatPiece
}
