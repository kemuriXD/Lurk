package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.ChatMessage
import kotlin.time.Instant

/**
 * Keeps the place where the chat was lost until everything since then is here. At the start that is all of the
 * history. What arrives on the new connection before that waits, so that it comes after what was missed. Each function
 * gives what can go on now.
 */
internal class Gaps {
    private var newest: Instant? = null

    /** Nothing has come yet, so the history is taken as it is, with what was deleted in it. */
    private var isEmpty = true

    /** The newest message was cleared away, so filling a gap must not bring it back. */
    private var newestIsCleared = false
    private var gap: Gap? = null

    /** What came in while the gap is being filled. Null when nothing has to wait. */
    private var waiting: MutableList<ChatEvent>? = null

    fun arrived(events: List<ChatEvent>): List<ChatEvent> {
        val waits = waiting ?: return passOn(events)
        waits += events
        return emptyList()
    }

    /** The gap begins where the first connection was lost, also when the next ones are lost before it is filled. */
    fun lost(): List<ChatEvent> {
        if (gap == null) gap = Gap(newest, newestIsCleared)
        return stopWaiting()
    }

    fun connected(fillsGap: Boolean) {
        if (fillsGap) waiting = mutableListOf() else gap = null
    }

    fun filled(history: List<ChatEvent>): List<ChatEvent> {
        val missed = if (isEmpty) history else gap?.missedIn(history).orEmpty()
        gap = null
        return passOn(missed) + stopWaiting()
    }

    private fun stopWaiting(): List<ChatEvent> {
        val events = waiting.orEmpty()
        waiting = null
        return passOn(events)
    }

    private fun passOn(events: List<ChatEvent>): List<ChatEvent> {
        for (event in events) {
            if (event is ChatEvent.Message) {
                isEmpty = false
                val at = event.message.sentAt
                if (newest.let { it == null || at > it }) {
                    newest = at
                    newestIsCleared = false
                }
            } else if (event is ChatEvent.ChatCleared) {
                isEmpty = false
                newestIsCleared = true
                if (gap != null) gap = Gap(newest, isCleared = true)
            }
        }
        return events
    }
}

/** The time without a chat since [newest], the newest message there was. [isCleared] when that one was cleared away. */
private class Gap(
    private val newest: Instant?,
    private val isCleared: Boolean,
) {
    /**
     * The messages of [history] from the newest one on, oldest first, and what was deleted. The same millisecond
     * counts, since two messages can share one. What was deleted in the gap is left out: nobody has seen it. When the
     * whole chat was cleared in the gap, that comes first.
     */
    fun missedIn(history: List<ChatEvent>): List<ChatEvent> {
        val kept = LinkedHashMap<String, ChatMessage>()
        val removed = ArrayList<ChatEvent>()
        var hasNewer = false
        var wasCleared = false

        fun remove(id: String) {
            kept -= id
            removed += ChatEvent.Removed(id)
        }
        for (event in history) {
            when (event) {
                is ChatEvent.Message -> {
                    kept[event.message.id] = event.message
                    val isNewer = newest == null || event.message.sentAt > newest
                    hasNewer = hasNewer || isNewer
                    // A clear that an older message follows is from before the gap.
                    wasCleared = wasCleared && isNewer
                }

                is ChatEvent.Removed -> {
                    remove(event.messageId)
                }

                // By id, because what the same person has written since stays.
                is ChatEvent.UserCleared -> {
                    kept.values.filter { it.sender?.id == event.userId }.forEach {
                        remove(
                            it.id,
                        )
                    }
                }

                ChatEvent.ChatCleared -> {
                    kept.clear()
                    removed.clear()
                    // With nothing new before it, it can be the one that was seen.
                    wasCleared = !isCleared || hasNewer
                }

                else -> {
                    Unit
                }
            }
        }
        return listOfNotNull(ChatEvent.ChatCleared.takeIf { wasCleared }) +
            removed +
            kept.values
                .filter(::isMissed)
                .sortedBy { it.sentAt }
                .map { ChatEvent.Message(it) }
    }

    private fun isMissed(message: ChatMessage): Boolean =
        newest == null || message.sentAt > newest || (message.sentAt == newest && !isCleared)
}
