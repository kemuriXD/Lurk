package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.core.model.MessagePart
import io.github.kemurixd.lurk.emotes.EmoteSnapshot

/**
 * How messages become [ChatItem]s under one emote snapshot and one set of preferences. Immutable; the session builds a
 * new one when either changes.
 */
internal class ItemRules(
    val emotes: EmoteSnapshot,
    val prefs: ChatPreferences,
    private val selfLogin: String?,
    private val tokenizer: Tokenizer,
) {
    private val blockedUsers = lowercased(prefs.blockedUsers)
    private val blockedWords = lowercased(prefs.blockedWords.map(::bareWord))

    fun with(emotes: EmoteSnapshot) = ItemRules(emotes, prefs, selfLogin, tokenizer)

    fun with(prefs: ChatPreferences) = ItemRules(emotes, prefs, selfLogin, tokenizer)

    /** A blocked login, or a blocked word anywhere in the text (whole words, ignoring case and punctuation). */
    fun isBlocked(message: ChatMessage): Boolean {
        val login = message.sender?.login
        val byUser = login != null && login.lowercase() in blockedUsers
        return byUser ||
            (blockedWords.isNotEmpty() && message.text.split(' ').any { bareWord(it).lowercase() in blockedWords })
    }

    fun item(message: ChatMessage): ChatItem {
        val parts = tokenizer.tokenize(message, emotes, prefs.ffzEffects)
        return ChatItem(message, parts, classify(message, parts), emoteGeneration = emotes.generation)
    }

    fun retokenized(item: ChatItem): ChatItem = item(item.message).copy(deleted = item.deleted)

    /** The same item when its highlight stays. */
    fun reclassified(item: ChatItem): ChatItem {
        val highlight = classify(item.message, item.parts)
        return if (highlight == item.highlight) item else item.copy(highlight = highlight)
    }

    /** The pinned message, marked [HighlightType.KICK_PINNED] when that highlight is on. */
    fun pinned(message: ChatMessage): ChatItem {
        val item = item(message)
        return if (HighlightType.KICK_PINNED in prefs.highlights) {
            item.copy(highlight = Highlight(HighlightType.KICK_PINNED))
        } else {
            item
        }
    }

    private fun classify(
        message: ChatMessage,
        parts: List<MessagePart>,
    ): Highlight? = HighlightClassifier.classify(message, parts, prefs.highlights, selfLogin)
}

private fun lowercased(values: Iterable<String>): Set<String> =
    values.mapNotNullTo(HashSet()) { value -> value.lowercase().takeIf { it.isNotBlank() } }
