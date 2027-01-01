package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.ChannelRef
import kotlin.time.Instant

/** The card about somebody in the open chat. */
data class ChatPerson(
    /** Their name and badges as on the line that was tapped. */
    val author: ChatAuthor,
    /** Their own channel. */
    val channel: ChannelRef,
    /** Null until it is known, or when there is none. */
    val pictureUrl: String? = null,
    /** What they wrote since the viewer joined, newest first. The same objects as in [ChatUiState.rows]. */
    val rows: List<ChatRow> = emptyList(),
    /** Their messages are left out of every chat on this service. */
    val hidden: Boolean = false,
    /** Null until [ChatPersonIntent.OpenHistory]. Nothing is asked of an archive before that. */
    val history: ChatHistory? = null,
)

/** What a public archive has kept of somebody in this channel. */
data class ChatHistory(
    val state: ChatHistoryState,
    /** The same archive's website for this channel, for a browser. */
    val website: String,
    /** Newest first, and only what fits [search]. */
    val days: List<ChatDay> = emptyList(),
    /** What is looked for in the messages that are there. Empty shows all of them. */
    val search: String = "",
    /**
     * There may be older ones: [ChatPersonIntent.LoadMoreHistory] when the end of the list is on screen. [days] can be
     * empty then.
     */
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    /** The older ones didn't come. [ChatPersonIntent.LoadMoreHistory] asks again. */
    val moreFailed: Boolean = false,
)

enum class ChatHistoryState {
    LOADING,
    READY,

    /** The archive doesn't keep the channel, has nothing of them, or one of the two asked to be left out. */
    NOTHING_KEPT,

    /** The archive doesn't answer. [ChatPersonIntent.OpenHistory] tries again. */
    CANT_LOAD,
}

/** The messages of one day where the viewer is, which began at [start]. */
data class ChatDay(
    val start: Instant,
    val rows: List<ChatRow>,
)
