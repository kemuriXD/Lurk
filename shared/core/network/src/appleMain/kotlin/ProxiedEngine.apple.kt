package io.github.kemurixd.lurk.core.network

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.ChallengeHandler
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLCredentialPersistence
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.credentialWithUser
import platform.Foundation.setValue
import kotlin.io.encoding.Base64

/**
 * The system asks for the proxy login only when it opens a tunnel, which it does for HTTPS. A plain HTTP request gets
 * the proxy's 407 back as its response instead, so those carry the login from the start.
 */
actual fun proxiedEngine(proxy: EngineProxy.Http): HttpClientEngine {
    val login = if (proxy.username == null && proxy.password == null) null else ProxyLogin(proxy)
    return appleEngine(
        onChallenge = answerWith(login),
        configureRequest = { if (login != null) addLoginToPlainHttp(login) },
        configureSession = {
            connectionProxyDictionary = proxySettings(proxy)
            // Keeps the login out of the system's shared credential store.
            URLCredentialStorage = null
        },
    )
}

internal class ProxyLogin(
    proxy: EngineProxy.Http,
) {
    val user = proxy.username.orEmpty()
    val password = proxy.password.orEmpty()
}

/** Only for plain HTTP. On an HTTPS request the header would travel through the tunnel to the site itself. */
internal fun NSMutableURLRequest.addLoginToPlainHttp(login: ProxyLogin) {
    if (!URL?.scheme.equals("http", ignoreCase = true)) return
    val encoded = Base64.encode("${login.user}:${login.password}".encodeToByteArray())
    setValue("Basic $encoded", forHTTPHeaderField = "Proxy-Authorization")
}

/**
 * Gives [login] to a proxy that asks for it, once. A second request means it was refused. The system would then fail
 * the request like a lost connection, so this throws instead: Ktor cancels that one request and reports the exception.
 */
@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
internal fun answerWith(login: ProxyLogin?): ChallengeHandler =
    { _, _, challenge, answer ->
        if (!challenge.protectionSpace.isProxy()) {
            answer(NSURLSessionAuthChallengePerformDefaultHandling, challenge.proposedCredential)
        } else if (login == null || challenge.previousFailureCount.toInt() > 0) {
            throw ProxyLoginRefusedException()
        } else {
            val credential =
                NSURLCredential.credentialWithUser(
                    login.user,
                    login.password,
                    NSURLCredentialPersistence.NSURLCredentialPersistenceNone,
                )
            answer(NSURLSessionAuthChallengeUseCredential, credential)
        }
    }

/** Ktor's own proxy setting leaves HTTPS out. The named constants for these keys only exist on macOS. */
internal fun proxySettings(proxy: EngineProxy.Http): Map<Any?, Any?> =
    listOf("HTTP", "HTTPS")
        .flatMap { listOf("${it}Enable" to 1, "${it}Proxy" to proxy.host, "${it}Port" to proxy.port) }
        .toMap()
