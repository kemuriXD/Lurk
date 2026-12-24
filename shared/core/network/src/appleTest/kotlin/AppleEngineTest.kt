package io.github.kemurixd.lurk.core.network

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.ktor.client.engine.darwin.DarwinHttpRequestException
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode.Companion.ProxyAuthenticationRequired
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import platform.Foundation.NSError
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLCache
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorNotConnectedToInternet
import platform.Foundation.NSURLRequest
import platform.Foundation.valueForHTTPHeaderField
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

private const val TIMEOUT_MS = 20_000L

// tcpmux: nothing listens there.
private const val CLOSED_PORT = 1
private const val CACHE_WRITE_MS = 500L
private const val TLS_HANDSHAKE_RECORD: Byte = 0x16

class AppleEngineTest {
    private fun basic(
        user: String,
        pass: String,
    ) = "Basic " + Base64.encode("$user:$pass".encodeToByteArray())

    /** Runs [block] against a fresh local proxy that is always shut down afterwards. */
    private fun withProxy(
        accepts: String? = null,
        block: suspend (LocalProxy) -> Unit,
    ) = runBlocking {
        val proxy = LocalProxy.start(accepts)
        try {
            withTimeout(TIMEOUT_MS) { block(proxy) }
        } finally {
            proxy.close()
        }
    }

    @Test
    fun refusedConnectionBecomesLurkError() =
        runBlocking {
            val client = createHttpClient()
            val failure = assertFailsWith<LurkException> { client.get("http://127.0.0.1:$CLOSED_PORT") }
            client.close()
            assertEquals(LurkError.Offline, failure.error)
        }

    @Test
    fun offlineErrorMapsToOffline() {
        val error = NSError.errorWithDomain(NSURLErrorDomain, NSURLErrorNotConnectedToInternet, null)
        assertEquals(LurkError.Offline, mapThrowable(DarwinHttpRequestException(error)))
    }

    @Test
    fun proxyCarriesPlainRequest() =
        withProxy { proxy ->
            val client = createHttpClient(engine = proxiedEngine(EngineProxy.Http("127.0.0.1", proxy.port)))
            assertEquals("ok", client.get("http://target.example/x.m3u8").bodyAsText())
            client.close()
            assertEquals("GET http://target.example/x.m3u8 HTTP/1.1", proxy.requests.receive().line)
        }

    @Test
    fun proxyCredentialsAreUsedAndHidden() =
        withProxy(accepts = basic("user", "pass")) { proxy ->
            val config = EngineProxy.Http("127.0.0.1", proxy.port, "user", "pass")
            val client = createHttpClient(engine = proxiedEngine(config))
            assertEquals("ok", client.get("http://target.example/x.m3u8").bodyAsText())
            client.close()
            assertFalse("user" in config.toString())
            assertFalse("pass" in config.toString())
        }

    @Test
    fun proxyCredentialsAreUsedForHttps() =
        withProxy(accepts = basic("us\u00e9r", "p\u00e4ss")) { proxy ->
            val config = EngineProxy.Http("127.0.0.1", proxy.port, "us\u00e9r", "p\u00e4ss")
            val client = createHttpClient(engine = proxiedEngine(config))
            // The local proxy only opens the tunnel, so the TLS handshake that follows has nobody to talk to.
            assertFailsWith<LurkException> { client.get("https://target.example/x.m3u8") }
            client.close()
            assertEquals(TLS_HANDSHAKE_RECORD, proxy.firstTunnelByte.await())
            assertEquals("CONNECT target.example:443 HTTP/1.1", proxy.requests.receive().line)
        }

    @Test
    fun proxyLoginIsNotPutOnRequestsTheSiteWouldSee() {
        val login = ProxyLogin(EngineProxy.Http("127.0.0.1", CLOSED_PORT, "user", "pass"))

        fun headerFor(url: String): String? {
            val request = NSMutableURLRequest.requestWithURL(NSURL(string = url))
            request.addLoginToPlainHttp(login)
            return request.valueForHTTPHeaderField("Proxy-Authorization")
        }

        assertEquals(basic("user", "pass"), headerFor("http://target.example/"))
        assertNull(headerFor("https://target.example/"))
    }

    @Test
    fun wrongProxyCredentialsFailWithoutLeaking() =
        withProxy(accepts = basic("user1", "right")) { proxy ->
            val config = EngineProxy.Http("127.0.0.1", proxy.port, "user1", "hunter2")
            listOf("http", "https").forEach { scheme ->
                val client = createHttpClient(engine = proxiedEngine(config))
                val failure = assertFailsWith<LurkException> { client.get("$scheme://target.example/x.m3u8") }
                client.close()
                val text = failure.stackTraceToString()
                listOf("user1", "hunter2", basic("user1", "hunter2")).forEach { secret ->
                    assertFalse(secret in text, "$scheme failure shows the proxy login")
                }
                if (scheme == "http") assertEquals(LurkError.Http(ProxyAuthenticationRequired.value), failure.error)
            }
        }

    @Test
    fun deadProxyNeverFallsBackToADirectConnection() =
        withProxy { origin ->
            val dead = EngineProxy.Http("127.0.0.1", CLOSED_PORT, "user1", "hunter2")
            val client = createHttpClient(engine = proxiedEngine(dead))
            val failure =
                assertFailsWith<LurkException> { client.get("http://127.0.0.1:${origin.port}/x.m3u8") }
            client.close()
            assertEquals(LurkError.Offline, failure.error)
            assertEquals(0, origin.connections.value, "the request went out without the proxy")
            assertFalse("hunter2" in failure.stackTraceToString())
        }

    @Test
    fun responsesAreNotKeptInTheSystemCache() =
        withProxy { server ->
            val url = "http://127.0.0.1:${server.port}/cacheable"
            val viaProxy = proxiedEngine(EngineProxy.Http("127.0.0.1", server.port))
            listOf(defaultEngine(), viaProxy).forEach { engine ->
                val client = createHttpClient(engine = engine)
                assertEquals("ok", client.get(url).bodyAsText())
                client.close()
                // The system writes its cache shortly after the response has been delivered.
                delay(CACHE_WRITE_MS)
                val request = NSURLRequest.requestWithURL(NSURL(string = url))
                assertNull(NSURLCache.sharedURLCache.cachedResponseForRequest(request))
            }
        }
}
