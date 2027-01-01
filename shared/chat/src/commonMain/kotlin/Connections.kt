package io.github.kemurixd.lurk.chat

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.NetworkStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The connections of one [ChatSession], one after the other, and the history around them. Everything goes to [inputs].
 *
 * The first connection waits for the history. A later one asks for it once the server has answered, so that nothing
 * slips through between the two.
 */
@Suppress("LongParameterList")
internal class Connections(
    platform: Platform,
    private val transport: ChatTransport,
    private val history: () -> ChatHistorySource?,
    private val wanted: StateFlow<Boolean>,
    private val network: NetworkStatus,
    private val batchInterval: Duration,
    private val clock: Clock,
    private val inputs: SendChannel<SessionInput>,
) {
    private val log = Logger.withTag("ChatSession")
    private val frameParser = ChatParsers.frames(platform)
    private val historyParser = ChatParsers.history(platform)

    suspend fun run() {
        fetchHistory()?.let { inputs.send(SessionInput.History(it)) }
        var fillsGap = false
        while (true) {
            wanted.first { it }
            if (connectOnce(fillsGap) == End.DROPPED) {
                val retryDelay = CompletableDeferred<Duration>()
                inputs.send(SessionInput.Dropped(retryDelay))
                waitToRetry(retryDelay.await())
            } else {
                inputs.send(SessionInput.Reconnecting)
            }
            fillsGap = history() != null
        }
    }

    /** Waits [retryDelay], or until the chat is wanted or the network there again after it wasn't. */
    private suspend fun waitToRetry(retryDelay: Duration) {
        withTimeoutOrNull(retryDelay) { merge(wanted.returns(), network.isOnline.returns()).first() }
    }

    private enum class End { DROPPED, REPLACED, NOT_WANTED }

    /**
     * Collects one connection until it ends. Pending events are always sent before this returns, so nothing from the
     * old connection is lost or reordered.
     */
    private suspend fun connectOnce(fillsGap: Boolean): End =
        coroutineScope {
            var end = End.DROPPED
            var filling: Job? = null
            try {
                framesWhileWanted { end = it }
                    .withFirst {
                        inputs.send(SessionInput.Connected(clock.now(), fillsGap))
                        if (fillsGap) {
                            filling = launch { inputs.send(SessionInput.Missed(fetchHistory().orEmpty())) }
                        }
                    }.transformWhile { frame ->
                        val events = frameParser.parse(frame)
                        val reconnectAt = events.indexOfFirst { it is ChatEvent.ReconnectRequested }
                        val kept = if (reconnectAt < 0) events else events.subList(0, reconnectAt + 1)
                        kept.forEach { emit(it) }
                        reconnectAt < 0
                    }.batched(batchInterval)
                    .collect { batch ->
                        if (batch.any { it is ChatEvent.ReconnectRequested }) end = End.REPLACED
                        inputs.send(SessionInput.Batch(batch))
                    }
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                log.i { "Chat connection cancelled by the transport (${e::class.simpleName})" }
            } catch (e: LurkException) {
                log.i { "Chat connection dropped: ${e.error}" }
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                log.w { "Chat connection dropped unexpectedly: ${e::class.simpleName}" }
            }
            filling?.cancelAndJoin()
            end
        }

    /**
     * The frames of one connection. It ends like the connection does, or after [onEnd] once nobody wants the chat any
     * more or the network has been away. Ending it rather than cancelling the collector lets what has already arrived
     * through.
     */
    private fun framesWhileWanted(onEnd: (End) -> Unit): Flow<String> {
        val frames =
            transport
                .frames()
                .map<String, Signal> { Signal.Frame(it) }
                .onCompletion { cause -> if (cause == null) emit(Signal.Over(null)) }
                .catch { emit(Signal.Over(it)) }
        val unwanted = wanted.filter { !it }.map { Signal.Unwanted }
        val online = network.isOnline.map { Signal.Network(it) }
        var wentAway = false
        return merge(frames, unwanted, online).transformWhile { signal ->
            when (signal) {
                is Signal.Frame -> {
                    // It still talks, so the network it uses can't be gone.
                    wentAway = false
                    emit(signal.text)
                    true
                }

                is Signal.Network -> {
                    val replace = signal.isThere && wentAway
                    wentAway = !signal.isThere
                    if (replace) onEnd(End.REPLACED)
                    !replace
                }

                is Signal.Over -> {
                    signal.cause?.let { throw it }
                    false
                }

                Signal.Unwanted -> {
                    onEnd(End.NOT_WANTED)
                    false
                }
            }
        }
    }

    private sealed interface Signal {
        class Frame(
            val text: String,
        ) : Signal

        class Over(
            val cause: Throwable?,
        ) : Signal

        class Network(
            val isThere: Boolean,
        ) : Signal

        data object Unwanted : Signal
    }

    /**
     * The parsed history, or null when there is none, the fetch failed, took longer than [HISTORY_TIMEOUT] or was
     * cancelled by the source itself. Live chat waits for it, so none of these may end the connection loop.
     */
    private suspend fun fetchHistory(): List<ChatEvent>? {
        val source = history() ?: return null
        return try {
            val body = withTimeoutOrNull(HISTORY_TIMEOUT) { source.fetch() }
            if (body == null) log.w { "Chat history timed out" }
            body?.let(historyParser)
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            log.w { "Chat history cancelled by the source (${e::class.simpleName})" }
            null
        } catch (e: LurkException) {
            log.w { "Chat history failed: ${e.error}" }
            null
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log.w { "Chat history failed unexpectedly: ${e::class.simpleName}" }
            null
        }
    }

    private companion object {
        val HISTORY_TIMEOUT = 10.seconds
    }
}

/** Emits each time this turns true after it was false. */
private fun StateFlow<Boolean>.returns(): Flow<Boolean> {
    var was = true
    return transformWhile {
        if (it && !was) emit(true)
        was = it
        true
    }
}

/** Calls [onFirst] before the first item goes on. */
private fun <T> Flow<T>.withFirst(onFirst: suspend () -> Unit): Flow<T> =
    flow {
        var first = true
        collect {
            if (first) onFirst()
            first = false
            emit(it)
        }
    }
