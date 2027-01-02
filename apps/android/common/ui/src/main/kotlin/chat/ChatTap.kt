package io.github.kemurixd.lurk.android.common.ui.chat

import io.github.kemurixd.lurk.feature.chat.ChatAuthor
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRow

/** What somebody asks for with a finger on a line of chat. */
sealed interface ChatTap {
    data class Link(
        val url: String,
    ) : ChatTap

    /** The name was tapped. */
    data class Person(
        val author: ChatAuthor,
    ) : ChatTap

    data class Emote(
        val emote: ChatPiece.Emote,
    ) : ChatTap

    /** The line was held, anywhere in it. */
    data class Held(
        val row: ChatRow,
    ) : ChatTap
}

/** What a tap on the line of [row] asks for. Null when that is for the line itself. */
internal fun RowTap.on(row: ChatRow): ChatTap? =
    when (this) {
        is RowTap.Link -> ChatTap.Link(url)
        is RowTap.Emote -> ChatTap.Emote(emote)
        RowTap.Name -> row.author?.let(ChatTap::Person)
        RowTap.Held -> ChatTap.Held(row)
        RowTap.Reveal -> null
    }
