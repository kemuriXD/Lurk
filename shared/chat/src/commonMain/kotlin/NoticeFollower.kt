package io.github.kemurixd.lurk.chat

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.network.Backoff
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Collects [source] while there is a chat, again and again. An error ends here. */
internal class NoticeFollower(
    private val source: NoticeSource,
    private val inputs: SendChannel<SessionInput>,
    private val time: TimeSource,
    private val backoff: Backoff = Backoff(base = 2.seconds, max = 5.minutes),
) {
    private val log = Logger.withTag("ChatSession")

    suspend fun run(joined: StateFlow<Int?>) {
        joined.collectLatest { connection ->
            if (connection == null) return@collectLatest
            var attempt = 0
            while (true) {
                val begin = time.markNow()
                collectOnce()
                if (begin.elapsedNow() >= HEALTHY_AFTER) attempt = 0
                delay(backoff.delayFor(attempt++))
            }
        }
    }

    private suspend fun collectOnce() {
        try {
            inputs.send(SessionInput.AskingForNotices)
            source.updates().collect { inputs.send(SessionInput.Notices(it)) }
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            log.i { "Chat notices cancelled by the source (${e::class.simpleName})" }
        } catch (e: LurkException) {
            log.i { "Chat notices failed: ${e.error}" }
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log.w { "Chat notices failed unexpectedly: ${e::class.simpleName}" }
        }
    }

    private companion object {
        val HEALTHY_AFTER = 1.minutes
    }
}

/** Remembers what has changed since the notices were asked for, because the answer can be older than that. */
internal class ChangedNotices {
    private enum class Kind { PIN, POLL, PREDICTION, TRAIN, RULES }

    private val changed = mutableSetOf<Kind>()

    fun forget() = changed.clear()

    fun note(event: ChatEvent) {
        kindOf(event)?.let { changed += it }
    }

    fun stillTrue(update: NoticeUpdate): List<ChatEvent> =
        when (update) {
            is NoticeUpdate.Standing -> update.events.filter { kindOf(it) !in changed }
            is NoticeUpdate.Changed -> listOf(update.event).onEach(::note)
        }

    private fun kindOf(event: ChatEvent): Kind? =
        when (event) {
            is ChatEvent.Pinned, is ChatEvent.Unpinned -> Kind.PIN
            is ChatEvent.PollChanged -> Kind.POLL
            is ChatEvent.PredictionChanged -> Kind.PREDICTION
            is ChatEvent.TrainChanged -> Kind.TRAIN
            is ChatEvent.RoomState -> Kind.RULES
            else -> null
        }
}
