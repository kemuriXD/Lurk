package io.github.kemurixd.lurk.core.network

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode.Companion.ProxyAuthenticationRequired
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

// tcpmux: nothing listens there.
private const val CLOSED_PORT = 1
private const val SHORT_TIMEOUT_MS = 1_000L
private const val CONCURRENT_REQUESTS = 6

class AppleProxyFailureTest {
    @Test
    fun wrongProxyCredentialsFailWithoutLeaking() =
        withProxy(accepts = basic("user1", "right")) { proxy ->
            val config = EngineProxy.Http("127.0.0.1", proxy.port, "user1", "hunter2")
            listOf("http", "https").forEach { scheme ->
                val client = createHttpClient(engine = proxiedEngine(config))
                val failure = assertFailsWith<LurkException> { client.get("$scheme://target.example/x.m3u8") }
                client.close()
                val text = failure.stackTraceToString()
                val login = basic("user1", "hunter2").removePrefix("Basic ")
                listOf("user1", "hunter2", login, "127.0.0.1", ":${proxy.port}").forEach { secret ->
                    assertFalse(secret in text, "$scheme failure shows the proxy or its login")
                }
                assertEquals(LurkError.Http(ProxyAuthenticationRequired.value), failure.error, scheme)
            }
        }

    @Test
    fun missingProxyLoginIsToldApartFromADeadProxy() =
        withProxy(accepts = basic("user1", "right")) { proxy ->
            listOf("http", "https").forEach { scheme ->
                val client = createHttpClient(engine = proxiedEngine(EngineProxy.Http("127.0.0.1", proxy.port)))
                val failure = assertFailsWith<LurkException> { client.get("$scheme://target.example/x.m3u8") }
                client.close()
                assertEquals(LurkError.Http(ProxyAuthenticationRequired.value), failure.error, scheme)
            }
        }

    @Test
    fun deadProxyIsOfflineForHttps() =
        runBlocking {
            val dead = EngineProxy.Http("127.0.0.1", CLOSED_PORT, "user1", "hunter2")
            val client = createHttpClient(engine = proxiedEngine(dead))
            val failure = assertFailsWith<LurkException> { client.get("https://target.example/x.m3u8") }
            client.close()
            assertEquals(LurkError.Offline, failure.error)
        }

    @Test
    fun slowProxyIsATimeout() =
        withProxy(silent = true) { proxy ->
            val config = EngineProxy.Http("127.0.0.1", proxy.port, "user1", "hunter2")
            listOf("http", "https").forEach { scheme ->
                val client = createHttpClient(engine = proxiedEngine(config), requestTimeoutMs = SHORT_TIMEOUT_MS)
                val failure = assertFailsWith<LurkException> { client.get("$scheme://target.example/x.m3u8") }
                client.close()
                assertEquals(LurkError.Timeout, failure.error, scheme)
            }
        }

    @Test
    fun refusalOnlyMarksTheRequestThatWasRefused() =
        withProxy(accepts = basic("user1", "right"), openHost = "open.example") { proxy ->
            val config = EngineProxy.Http("127.0.0.1", proxy.port, "user1", "hunter2")
            val client = createHttpClient(engine = proxiedEngine(config))

            suspend fun errorFor(host: String): LurkError =
                assertFailsWith<LurkException> { client.get("https://$host/x.m3u8") }.error

            val hosts = List(CONCURRENT_REQUESTS) { if (it % 2 == 0) "refused$it.example" else "open.example" }
            val errors = coroutineScope { hosts.map { async { errorFor(it) } }.awaitAll() }
            val afterwards = errorFor("open.example")
            client.close()

            // An open tunnel closes before TLS, which is an ordinary connection failure.
            val expected =
                hosts.map {
                    if (it == "open.example") LurkError.Offline else LurkError.Http(ProxyAuthenticationRequired.value)
                }
            assertEquals(expected, errors)
            assertEquals(LurkError.Offline, afterwards)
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
}
