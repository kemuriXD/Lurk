package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ChatItem
import io.github.kemurixd.lurk.core.model.Badge
import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.Cheermote
import io.github.kemurixd.lurk.core.model.MessageKind
import io.github.kemurixd.lurk.core.model.Paint
import io.github.kemurixd.lurk.emotes.seventv.Cosmetics

private const val CLEARED = "cleared"

/** The pictures of a channel that messages only name. */
internal class ChannelPictures(
    val badges: Map<String, Badge> = emptyMap(),
    val cheermotes: List<Cheermote> = emptyList(),
)

/**
 * Turns the session's items into rows. It keeps the rows of the last call, and gives the same one again as long as
 * nothing in it has changed, and the same list when that is true for all. Not for use from two coroutines at once.
 */
internal class RowBuilder(
    selfLogin: String?,
) {
    private val pieces = PieceBuilder(selfLogin)

    private class Built(
        val item: ChatItem,
        val pictures: ChannelPictures,
        val paint: Paint?,
        val sevenTvBadge: Badge?,
        /** Null for an item that isn't shown. */
        val row: ChatRow?,
    )

    private var built: Map<String, Built> = emptyMap()
    private var last: List<ChatRow> = emptyList()

    fun rows(
        items: List<ChatItem>,
        pictures: ChannelPictures,
        cosmetics: Cosmetics,
        filter: ChatFilter = ChatFilter(),
    ): List<ChatRow> {
        val wholeGifts = items.mapNotNullTo(HashSet()) { item -> item.message.takeIf(::isWholeGift)?.let(::giftOf) }
        val next = LinkedHashMap<String, Built>(items.size * 2)
        val rows = ArrayList<ChatRow>(items.size)
        for (item in items) {
            val now =
                built[item.message.id]?.takeIf { it.isStill(item, pictures, cosmetics) }
                    ?: build(item, pictures, cosmetics)
            next[item.message.id] = now
            val toldAlready = !isWholeGift(item.message) && giftOf(item.message)?.let { it in wholeGifts } == true
            if (now.row != null && !toldAlready && filter.lets(now.row)) rows += now.row
        }
        built = next
        if (!rows.isSameAs(last)) last = rows
        return last
    }

    /** What [author] wrote of the items in the last call, hidden or not, newest first. */
    fun rowsOf(author: ChatAuthor): List<ChatRow> =
        built.values
            .mapNotNull { it.row }
            .filter { it.author?.isSameAs(author) == true }
            .asReversed()

    private fun List<ChatRow>.isSameAs(other: List<ChatRow>) =
        size == other.size && indices.all { this[it] === other[it] }

    /** One row on its own, such as the pinned message. */
    fun row(
        item: ChatItem,
        pictures: ChannelPictures,
        cosmetics: Cosmetics,
    ): ChatRow? = build(item, pictures, cosmetics).row

    private fun Built.isStill(
        item: ChatItem,
        pictures: ChannelPictures,
        cosmetics: Cosmetics,
    ): Boolean {
        val user = item.message.sender?.id
        return this.item === item && this.pictures === pictures &&
            paint === user?.let(cosmetics::paintFor) && sevenTvBadge === user?.let(cosmetics::badgeFor)
    }

    private fun build(
        item: ChatItem,
        pictures: ChannelPictures,
        cosmetics: Cosmetics,
    ): Built {
        val user = item.message.sender?.id
        val paint = user?.let(cosmetics::paintFor)
        val badge = user?.let(cosmetics::badgeFor)
        val row =
            if (item.message.kind ==
                MessageKind.SYSTEM
            ) {
                line(item.message)
            } else {
                message(item, pictures, paint, badge)
            }
        return Built(item, pictures, paint, badge, row)
    }

    /** Losing the connection has no line: [ChatUiState.connection] says it. */
    private fun line(message: ChatMessage): ChatRow? =
        if (message.tags["system"] == CLEARED) {
            ChatRow(
                message.id,
                ChatRowKind.LINE,
                message.sentAt,
                author = null,
                emptyList(),
                heading = "Chat was cleared",
            )
        } else {
            null
        }

    private fun message(
        item: ChatItem,
        pictures: ChannelPictures,
        paint: Paint?,
        sevenTvBadge: Badge?,
    ): ChatRow? {
        val message = item.message
        val heading = headingOf(item)
        val content = if (item.deleted) emptyList() else pieces.of(item, pictures)
        if (heading == null && content.isEmpty() && !item.deleted) return null
        return ChatRow(
            id = message.id,
            kind = ChatRowKind.MESSAGE,
            sentAt = message.sentAt.takeIf { it.toEpochMilliseconds() > 0 },
            author = message.sender?.let { authorOf(it, message.platform, pictures, paint, sevenTvBadge) },
            pieces = content,
            heading = heading,
            highlight = item.highlight?.type,
            reply = message.reply?.takeIf { !item.deleted }?.let { ChatReply(it.parentLogin, it.parentText) },
            deleted = item.deleted,
            action = message.action,
        )
    }
}
