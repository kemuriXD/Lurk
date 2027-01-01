package io.github.kemurixd.lurk.chat

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.DeviceTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.onClosed
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Notices that a connection has died without a word, as happens when a network goes away underneath it.
 *
 * Any frame is a sign of life. After [quietFor] without one the connection counts as dead, or is asked first where it
 * can be: then it has [answerWithin] to say anything at all.
 *
 * [time] has to go on while the device sleeps, and must not be one that can be set.
 */
class Heartbeat(
    private val quietFor: Duration,
    private val answerWithin: Duration = 10.seconds,
    private val time: TimeSource.WithComparableMarks = DeviceTime,
) {
    private val log = Logger.withTag("Heartbeat")

    /** [frames] as they come. Completes once the connection is dead; the caller then closes it. */
    fun watch(
        frames: Flow<String>,
        ask: (suspend () -> Unit)? = null,
    ): Flow<String> =
        flow {
            coroutineScope {
                val incoming = frames.produceIn(this)
                passOn(incoming, ask)
                incoming.cancel()
            }
        }

    private suspend fun FlowCollector<String>.passOn(
        incoming: ReceiveChannel<String>,
        ask: (suspend () -> Unit)?,
    ) {
        var heard: TimeMark = time.markNow()
        var asked: TimeMark? = null
        while (true) {
            val left = asked?.let { answerWithin - it.elapsedNow() } ?: (quietFor - heard.elapsedNow())
            if (left > Duration.ZERO) {
                val next = incoming.nextWithin(left) ?: continue
                next.onClosed { cause -> cause?.let { throw it } }
                if (next.isClosed) return
                heard = time.markNow()
                asked = null
                emit(next.getOrThrow())
            } else if (ask != null && asked == null) {
                asked = time.markNow()
                withTimeoutOrNull(answerWithin) { ask() }
            } else {
                log.i { "The connection has gone quiet" }
                return
            }
        }
    }

    /** Null when nothing came. Waits [LOOK_AGAIN] at most, because waiting stands still while the device sleeps. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun ReceiveChannel<String>.nextWithin(wait: Duration) =
        select {
            onReceiveCatching { it }
            onTimeout(minOf(wait, LOOK_AGAIN)) { null }
        }

    private companion object {
        val LOOK_AGAIN = 5.seconds
    }
}
