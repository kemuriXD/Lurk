package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.chat.ArchiveSubject
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.Platform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

private const val MOST_KEPT = 5_000

/** How many pages are asked for in one go when they bring nothing. The archive is somebody else's. */
private const val MOST_AT_ONCE = 4

/**
 * What the archive has of one person, a piece at a time. [subjectOf] gives null when their number can't be found.
 * Cancelling [scope] ends it.
 */
internal class PersonHistory(
    private val archive: ChatArchive,
    private val subjectOf: suspend () -> ArchiveSubject?,
    private val rowsOf: (List<ChatMessage>) -> List<ChatRow>,
    private val website: String,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
) {
    private class Kept(
        val row: ChatRow,
        val text: String,
    )

    /** [skip] messages of the first of [months] are there already. */
    private class Loaded(
        val state: ChatHistoryState = ChatHistoryState.LOADING,
        val subject: ArchiveSubject? = null,
        val kept: List<Kept> = emptyList(),
        val months: List<ArchiveMonth> = emptyList(),
        val skip: Int = 0,
        val loadingMore: Boolean = false,
        val moreFailed: Boolean = false,
    ) {
        val hasMore get() = state == ChatHistoryState.READY && months.isNotEmpty() && kept.size < MOST_KEPT

        fun more(
            loading: Boolean,
            failed: Boolean,
        ) = Loaded(state, subject, kept, months, skip, loading, failed)
    }

    private val loaded = MutableStateFlow(Loaded())
    private val words = MutableStateFlow("")
    private var work: Job = scope.launch { begin() }

    val state: Flow<ChatHistory> = combine(loaded, words, ::shown)

    fun stop() = scope.cancel()

    fun search(text: String) {
        words.value = text
    }

    /** Does nothing unless the last try failed. */
    fun tryAgain() {
        if (work.isActive || loaded.value.state != ChatHistoryState.CANT_LOAD) return
        loaded.value = Loaded()
        work = scope.launch { begin() }
    }

    fun loadMore() {
        val now = loaded.value
        if (work.isActive || !now.hasMore) return
        loaded.value = now.more(loading = true, failed = false)
        work =
            scope.launch {
                try {
                    loaded.value = now.withNext()
                } catch (_: LurkException) {
                    loaded.update { now.more(loading = false, failed = true) }
                }
            }
    }

    private suspend fun begin() {
        loaded.value =
            try {
                val subject = subjectOf() ?: throw LurkException(LurkError.NotFound)
                val start = Loaded(ChatHistoryState.READY, subject, months = archive.months(subject))
                start.withNext().let {
                    if (it.kept.isEmpty() && !it.hasMore) Loaded(ChatHistoryState.NOTHING_KEPT) else it
                }
            } catch (e: LurkException) {
                Loaded(if (e.error.saysNo()) ChatHistoryState.NOTHING_KEPT else ChatHistoryState.CANT_LOAD)
            }
    }

    /** With the next piece that has something in it, if one of the next few has. */
    private suspend fun Loaded.withNext(): Loaded {
        var now = this
        var asked = 0
        while (now.hasMore && now.kept.size == kept.size && asked++ < MOST_AT_ONCE) {
            now = now.withNextPiece(checkNotNull(subject))
        }
        return now.more(loading = false, failed = false)
    }

    private suspend fun Loaded.withNextPiece(subject: ArchiveSubject): Loaded {
        val page = archive.page(subject, months.first(), skip)
        // What was written in the meantime moves everything further back.
        val known = kept.mapTo(HashSet()) { it.row.id }
        val new = page.messages.filter { known.add(it.id) }
        val textOf = new.associate { it.id to it.text }
        val rows = rowsOf(new).map { Kept(it, textOf[it.id].orEmpty()) }
        // An archive that doesn't skip gives the same page again and again.
        val monthGoesOn = page.received >= ChatArchive.PAGE && rows.isNotEmpty()
        return Loaded(
            state = state,
            subject = subject,
            kept = kept + rows,
            months = if (monthGoesOn) months else months.drop(1),
            skip = if (monthGoesOn) skip + page.received else 0,
        )
    }

    private fun shown(
        now: Loaded,
        search: String,
    ): ChatHistory {
        val wanted = search.trim()
        val rows = now.kept.filter { wanted.isEmpty() || it.text.contains(wanted, ignoreCase = true) }.map { it.row }
        return ChatHistory(
            state = now.state,
            website = website,
            days = rows.byDay(zone),
            search = search,
            hasMore = now.hasMore,
            loadingMore = now.loadingMore,
            moreFailed = now.moreFailed,
        )
    }
}

/** It was asked and has nothing, or may not say. */
private fun LurkError.saysNo() = this == LurkError.NotFound || this == LurkError.Http(FORBIDDEN)

private const val FORBIDDEN = 403

private fun List<ChatRow>.byDay(zone: TimeZone): List<ChatDay> =
    mapNotNull { row -> row.sentAt?.let { it.toLocalDateTime(zone).date to row } }
        .groupBy({ it.first }, { it.second })
        .map { (date, rows) -> ChatDay(date.atStartOfDayIn(zone), rows) }

internal fun websiteFor(channel: ChannelRef): String =
    "https://lurkology.com/logs?c=${channel.login}" + if (channel.platform == Platform.KICK) "&p=kick" else ""
