package io.github.kemurixd.lurk.android.common.ui.chat

import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.feature.chat.ChatAuthor
import io.github.kemurixd.lurk.feature.chat.ChatColor
import io.github.kemurixd.lurk.feature.chat.ChatPicture
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind

internal val Pinto = ChatAuthor("1", "pinto", "pinto", ChatColor(0xFF7CC7FF.toInt(), 0xFF0B6CB0.toInt()))

internal fun message(
    id: Int,
    vararg pieces: ChatPiece = arrayOf(ChatPiece.Text("message $id")),
): ChatRow =
    ChatRow(
        id = "$id",
        kind = ChatRowKind.MESSAGE,
        sentAt = null,
        author = Pinto,
        pieces = pieces.toList(),
    )

internal fun emote(
    name: String = "wave",
    width: Int = 32,
    height: Int = 32,
): ChatPiece.Emote =
    ChatPiece.Emote(
        id = name,
        name = name,
        provider = EmoteProvider.SEVENTV,
        scope = EmoteScope.CHANNEL,
        picture =
            ChatPicture(
                width,
                height,
                List(4) { EmoteImage(it + 1, "https://pictures.invalid/$name/${it + 1}x.webp") },
            ),
        animated = true,
    )
