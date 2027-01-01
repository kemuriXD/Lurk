package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.MessageKind
import io.github.kemurixd.lurk.emotes.EmoteSnapshot
import kotlin.time.Clock

private const val CAPACITY = 1000
private const val SYSTEM_TAG = "system"
private const val RECONNECTING = "reconnecting"
private const val CLEARED = "cleared"

/** What a [ChatSession] shows: its items, the pinned message and the rules of the room. Used by one coroutine only. */
internal class ChatList(
    private val channel: ChatChannel,
    private var rules: ItemRules,
    private val clock: Clock,
) {
    private val buffer = RingBuffer<ChatItem>(CAPACITY)

    /** Ids of the buffered items; evicted and removed ids leave it, so it never outgrows the buffer. */
    private val seen = HashSet<String>()
    private var pinned: ChatItem? = null
    private var room = RoomRules()
    private var outageLines = 0
    private var clearedLines = 0

    fun snapshot(connection: ConnectionState) = ChatSnapshot(buffer.toList(), pinned, connection, room)

    /** Says in the chat that the connection was lost. */
    fun addOutage() = append(listOf(line(RECONNECTING, ++outageLines)))

    /** Applies events in order. Returns true when anything visible changed. */
    fun apply(events: List<ChatEvent>): Boolean {
        val batch = Batch()
        var pinChanged = false
        val roomBefore = room
        for (event in events) {
            when (event) {
                is ChatEvent.Message -> {
                    batch.add(event.message)
                }

                is ChatEvent.Removed -> {
                    batch.remove(event.messageId)
                }

                is ChatEvent.UserCleared -> {
                    batch.clearUser(event.userId)
                }

                is ChatEvent.Pinned -> {
                    pinned = rules.pinned(event.message)
                    pinChanged = true
                }

                is ChatEvent.Unpinned -> {
                    pinChanged = unpin(event.messageId) || pinChanged
                }

                ChatEvent.ChatCleared -> {
                    batch.clear()
                }

                is ChatEvent.RoomState -> {
                    room = room.with(event.values)
                }

                ChatEvent.ReconnectRequested -> {
                    // History may carry one too. Connections acts on those of the live connection.
                }
            }
        }
        val marked = batch.markBuffered()
        append(batch.added)
        return batch.added.isNotEmpty() || marked || pinChanged || room != roomBefore
    }

    private fun append(items: List<ChatItem>) {
        if (items.isEmpty()) return
        items.forEach { seen += it.message.id }
        buffer.addAll(items).forEach { seen -= it.message.id }
    }

    /** Clears the pin when [messageId] is null (the platform did not name one) or names the pinned message. */
    private fun unpin(messageId: String?): Boolean {
        val current = pinned
        val matches = current != null && (messageId == null || messageId == current.message.id)
        if (matches) pinned = null
        return matches
    }

    /** Builds the items again whose emotes are others now. Returns true when one was. */
    fun changeEmotes(snapshot: EmoteSnapshot): Boolean {
        // Signals queued behind one that already applied the latest snapshot have nothing left to do.
        if (snapshot === rules.emotes) return false
        rules = rules.with(snapshot)
        var changed = false
        // Any other generation means the parts were built from a different emote set.
        buffer.replaceAll { item ->
            if (item.emoteGeneration == snapshot.generation) {
                item
            } else {
                changed = true
                rules.retokenized(item)
            }
        }
        pinned?.takeIf { it.emoteGeneration != snapshot.generation }?.let {
            pinned = rules.pinned(it.message)
            changed = true
        }
        return changed
    }

    fun changePreferences(next: ChatPreferences): Boolean {
        val previous = rules.prefs
        if (next == previous) return false
        rules = rules.with(next)
        var changed = false
        if (next.blockedUsers != previous.blockedUsers || next.blockedWords != previous.blockedWords) {
            buffer.removeIf { item ->
                rules.isBlocked(item.message).also { blocked ->
                    if (blocked) {
                        seen -= item.message.id
                        changed = true
                    }
                }
            }
        }
        val retokenize = next.ffzEffects != previous.ffzEffects
        if (retokenize || next.highlights != previous.highlights) {
            buffer.replaceAll { item ->
                val now = if (retokenize) rules.retokenized(item) else rules.reclassified(item)
                changed = changed || now !== item
                now
            }
            val pin = pinned?.let { rules.pinned(it.message) }
            if (pin != pinned) {
                pinned = pin
                changed = true
            }
        }
        return changed
    }

    /** A line of the session's own. [number] sets it apart from the others of its [name]. */
    private fun line(
        name: String,
        number: Int,
    ): ChatItem {
        val message =
            ChatMessage(
                id = "$SYSTEM_TAG:$name:$number",
                platform = channel.platform,
                channelId = channel.channelId,
                sender = null,
                text = "",
                sentAt = clock.now(),
                kind = MessageKind.SYSTEM,
                tags = mapOf(SYSTEM_TAG to name),
            )
        return ChatItem(message, emptyList(), highlight = null, emoteGeneration = rules.emotes.generation)
    }

    /** The new items of one batch, plus the removals that still have to reach the buffer. */
    private inner class Batch {
        val added = ArrayList<ChatItem>()
        private val addedAt = HashMap<String, Int>()
        private val removedIds = HashSet<String>()
        private val clearedUsers = HashSet<String>()

        fun add(message: ChatMessage) {
            if (message.id in seen || message.id in addedAt || rules.isBlocked(message)) return
            addedAt[message.id] = added.size
            added += rules.item(message)
        }

        /** Empties the chat, this batch so far included, and leaves one line that says so. */
        fun clear() {
            buffer.removeIf { true }
            seen.clear()
            added.clear()
            addedAt.clear()
            added += line(CLEARED, ++clearedLines)
        }

        fun remove(messageId: String) {
            removedIds += messageId
            addedAt[messageId]?.let { added[it] = added[it].copy(deleted = true) }
        }

        /** Marks the user's messages so far; later ones in the same batch stay. */
        fun clearUser(userId: String) {
            clearedUsers += userId
            for (i in added.indices) {
                if (added[i].message.sender?.id == userId) added[i] = added[i].copy(deleted = true)
            }
        }

        /** One pass over the buffer for every removal in the batch. Returns true when an item changed. */
        fun markBuffered(): Boolean {
            if (removedIds.isEmpty() && clearedUsers.isEmpty()) return false
            var changed = false
            buffer.replaceAll { item ->
                val hit = item.message.id in removedIds || item.message.sender?.id in clearedUsers
                if (hit && !item.deleted) {
                    changed = true
                    item.copy(deleted = true)
                } else {
                    item
                }
            }
            return changed
        }
    }
}

/** Twitch's room tags on top of what is known: an update names only what changed. */
private fun RoomRules.with(values: Map<String, String>): RoomRules =
    RoomRules(
        slowSeconds = values["slow"]?.toIntOrNull() ?: slowSeconds,
        followersOnlyMinutes =
            values["followers-only"]?.toIntOrNull()?.let { minutes -> minutes.takeIf { it >= 0 } }
                ?: followersOnlyMinutes.takeIf { "followers-only" !in values },
        emotesOnly = values["emote-only"]?.let { it == "1" } ?: emotesOnly,
        subscribersOnly = values["subs-only"]?.let { it == "1" } ?: subscribersOnly,
    )
