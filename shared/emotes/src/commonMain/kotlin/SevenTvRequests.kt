package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.common.outcomeOf
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Requests to 7TV, which can take most of a minute to answer. */
internal class SevenTvRequests(
    private val http: HttpClient,
    private val health: SevenTvHealth,
) {
    /** While 7TV is down there is no second request, and only a [probe] gets the long time. */
    suspend fun text(
        url: String,
        probe: Boolean = false,
    ): String {
        val config = health.config
        val outcome =
            outcomeOf {
                when {
                    !health.isDown -> {
                        askAgainWhenSilent(
                            config.hedgeAfterMs.milliseconds,
                        ) { ask(url, config.timeoutMs) }
                    }

                    probe -> {
                        ask(url, config.timeoutMs)
                    }

                    else -> {
                        http.get(url).bodyAsText()
                    }
                }
            }
        return when (outcome) {
            is Outcome.Success -> {
                health.worked()
                outcome.value
            }

            is Outcome.Failure -> {
                // A channel it doesn't know is an answer as well.
                if (outcome.error == LurkError.NotFound) health.worked() else health.failed(outcome.error)
                throw LurkException(outcome.error)
            }
        }
    }

    private suspend fun ask(
        url: String,
        timeoutMs: Long,
    ): String =
        http
            .get(url) {
                timeout {
                    requestTimeoutMillis = timeoutMs
                    // Without it OkHttp gives up after 10 seconds of silence.
                    socketTimeoutMillis = timeoutMs
                }
            }.bodyAsText()
}

/**
 * Runs [ask], and once more beside it when it hasn't ended after [silentFor]. The first answer counts and the other
 * request is let go. One that fails leaves it to the other.
 */
private suspend fun <T> askAgainWhenSilent(
    silentFor: Duration,
    ask: suspend () -> T,
): T =
    coroutineScope {
        val first = async { outcomeOf(ask) }
        val outcome =
            withTimeoutOrNull(silentFor) { first.await() } ?: run {
                val second = async { outcomeOf(ask) }
                val (earlier, other) =
                    select {
                        first.onAwait { it to second }
                        second.onAwait { it to first }
                    }
                if (earlier is Outcome.Success) earlier else other.await()
            }
        coroutineContext.cancelChildren()
        when (outcome) {
            is Outcome.Success -> outcome.value
            is Outcome.Failure -> throw LurkException(outcome.error)
        }
    }
