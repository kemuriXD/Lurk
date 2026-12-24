package io.github.kemurixd.lurk.core.network

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.ChallengeHandler
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.KtorNSURLSessionDelegate
import kotlinx.cinterop.UnsafeNumber
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration

actual fun defaultEngine(): HttpClientEngine = appleEngine()

/**
 * A Darwin engine on a session made here instead of by Ktor. Ktor's own session, when it is created on the main thread,
 * reports events on several threads at once. A WebSocket's "closed" can then overtake its "opened", which leaves the
 * connect call waiting forever. Without a queue of ours the system reports events one at a time, in order.
 */
@OptIn(UnsafeNumber::class)
internal fun appleEngine(
    onChallenge: ChallengeHandler? = null,
    configureRequest: NSMutableURLRequest.() -> Unit = {},
    configureSession: NSURLSessionConfiguration.() -> Unit = {},
): HttpClientEngine {
    val configuration =
        NSURLSessionConfiguration.defaultSessionConfiguration().apply {
            // The shared client keeps its own cookies.
            HTTPCookieStorage = null
            // The system would store responses, and the tokens in their addresses, in a cache file.
            URLCache = null
            configureSession()
        }
    val delegate = KtorNSURLSessionDelegate(onChallenge)
    val session = NSURLSession.sessionWithConfiguration(configuration, delegate, delegateQueue = null)
    return Darwin.create {
        usePreconfiguredSession(session, delegate)
        configureRequest(configureRequest)
    }
}
