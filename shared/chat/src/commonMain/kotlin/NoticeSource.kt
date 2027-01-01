package io.github.kemurixd.lurk.chat

import kotlinx.coroutines.flow.Flow

/**
 * What stands above one chat and doesn't come with its messages. The flow is cold: each collection asks what stands
 * now and then follows the changes, unless the chat's own connection brings those. It may end or throw at any time,
 * and is then collected again after a while. Without it there is still chat.
 */
fun interface NoticeSource {
    fun updates(): Flow<NoticeUpdate>
}

sealed interface NoticeUpdate {
    /** What stood when it was asked for, with a null for each that didn't. Loses against a [Changed] that came first. */
    data class Standing(
        val events: List<ChatEvent>,
    ) : NoticeUpdate

    data class Changed(
        val event: ChatEvent,
    ) : NoticeUpdate
}
