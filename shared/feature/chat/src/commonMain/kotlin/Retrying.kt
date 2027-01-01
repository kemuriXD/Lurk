package io.github.kemurixd.lurk.feature.chat

import co.touchlab.kermit.Logger
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.network.Backoff
import io.github.kemurixd.lurk.core.network.NetworkStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

/** Tries things again while they are [wanted], and at once when the network is back. */
internal class Retrying(
    private val wanted: StateFlow<Boolean>,
    private val network: NetworkStatus,
) {
    private val log = Logger.withTag("ChatFeed")

    suspend fun untilItWorks(
        what: String,
        backoff: Backoff,
        onFailure: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        var attempt = 0
        while (true) {
            wanted.first { it }
            if (succeeds(what, block)) return
            onFailure()
            waitToRetry(backoff.delayFor(attempt++))
        }
    }

    /** Waits for [time], or until the network is back after it was gone. */
    private suspend fun waitToRetry(time: Duration) {
        withTimeoutOrNull(time) {
            network.isOnline.first { !it }
            network.isOnline.first { it }
        }
    }

    /** False when [block] failed. That is logged by its type only, because messages can carry addresses. */
    private suspend fun succeeds(
        what: String,
        block: suspend () -> Unit,
    ): Boolean =
        try {
            block()
            true
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            log.w { "$what was cancelled from inside (${e::class.simpleName})" }
            false
        } catch (e: LurkException) {
            log.w { "$what failed: ${e.error}" }
            false
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            log.w { "$what failed unexpectedly: ${e::class.simpleName}" }
            false
        }
}
