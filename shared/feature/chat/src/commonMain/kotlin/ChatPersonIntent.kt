package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.Platform

/** What can be done about somebody in the chat. */
sealed interface ChatPersonIntent : ChatIntent {
    /** Opens the card, as [ChatViewModel.person]. It closes by itself when another stream opens. */
    data class Open(
        val author: ChatAuthor,
    ) : ChatPersonIntent

    data object Close : ChatPersonIntent

    /** Leaves out all their messages, in every chat of this service. Works without the card too. */
    data class Hide(
        val author: ChatAuthor,
    ) : ChatPersonIntent

    /** Takes back a [Hide]. What they wrote in the meantime shows again. */
    data class Show(
        val platform: Platform,
        val id: String,
    ) : ChatPersonIntent

    /** Asks a public archive for what they wrote in this channel before. It learns the viewer's address from that. */
    data object OpenHistory : ChatPersonIntent

    data object CloseHistory : ChatPersonIntent

    data object LoadMoreHistory : ChatPersonIntent

    /** Looks through the messages that are there. */
    data class SearchHistory(
        val text: String,
    ) : ChatPersonIntent
}
