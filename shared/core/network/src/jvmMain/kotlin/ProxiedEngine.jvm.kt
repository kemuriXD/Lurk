package io.github.kemurixd.lurk.core.network

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.net.InetSocketAddress
import java.net.Proxy

actual fun proxiedEngine(proxy: EngineProxy.Http): HttpClientEngine {
    val okHttp = proxiedOkHttpClient(proxy)
    return shuttingDownEngine(OkHttp.create { preconfigured = okHttp }, okHttp)
}

/** Ktor does not own a preconfigured client, so closing the engine also releases its threads and pool. */
internal fun shuttingDownEngine(
    delegate: HttpClientEngine,
    okHttp: OkHttpClient,
): HttpClientEngine =
    object : HttpClientEngine by delegate {
        override fun close() {
            delegate.close()
            okHttp.dispatcher.executorService.shutdown()
            okHttp.connectionPool.evictAll()
        }
    }

// Identical to ProxiedEngine.android.kt; keep the two files in step.
internal fun proxiedOkHttpClient(proxy: EngineProxy.Http): OkHttpClient =
    OkHttpClient
        .Builder()
        .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(proxy.host, proxy.port)))
        .proxyAuthenticator(ProxyLoginAuthenticator(proxy))
        .build()

/**
 * Sends the proxy's login once. When that is refused, or there is none, a plain HTTP request gets the 407 back as its
 * response. A tunnel has no response to give, and OkHttp would report it like a lost connection.
 */
private class ProxyLoginAuthenticator(
    proxy: EngineProxy.Http,
) : Authenticator {
    private val credential =
        if (proxy.username == null && proxy.password == null) {
            null
        } else {
            Credentials.basic(proxy.username.orEmpty(), proxy.password.orEmpty(), Charsets.UTF_8)
        }

    override fun authenticate(
        route: Route?,
        response: Response,
    ): Request? {
        val request = response.request
        val opensTunnel = request.method == "CONNECT"
        return when {
            // This went through the tunnel, so the 407 is the site's own and the login is none of its business.
            request.isHttps && !opensTunnel -> {
                null
            }

            credential != null && request.header("Proxy-Authorization") == null -> {
                request.newBuilder().header("Proxy-Authorization", credential).build()
            }

            opensTunnel && !response.isPreemptive() -> {
                throw ProxyLoginRefusedException()
            }

            else -> {
                null
            }
        }
    }

    /** OkHttp asks for a login with a made-up 407 before it has contacted the proxy. */
    private fun Response.isPreemptive() = challenges().any { it.scheme.equals("OkHttp-Preemptive", ignoreCase = true) }
}
