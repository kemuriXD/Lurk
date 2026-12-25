package io.github.kemurixd.lurk.core.network

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProxiedEngineTest {
    private val server = MockWebServer()

    @AfterTest
    fun tearDown() {
        server.close()
    }

    private fun http(
        username: String? = null,
        password: String? = null,
    ): EngineProxy.Http {
        server.start()
        return EngineProxy.Http("127.0.0.1", server.port, username, password)
    }

    private fun challenge() =
        MockResponse
            .Builder()
            .code(407)
            .addHeader("Proxy-Authenticate", "Basic realm=\"p\"")
            .build()

    @Test
    fun httpProxyCarriesRequest() =
        runBlocking {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(200)
                    .body("#EXTM3U")
                    .build(),
            )
            val client = createHttpClient(engine = proxiedEngine(http()))
            val body = client.get("http://target.example/x.m3u8").bodyAsText()
            client.close()
            assertEquals("#EXTM3U", body)
            assertEquals("GET http://target.example/x.m3u8 HTTP/1.1", server.takeRequest().requestLine)
        }

    @Test
    fun httpProxyAuthAfter407() =
        runBlocking {
            server.enqueue(challenge())
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(200)
                    .body("ok")
                    .build(),
            )
            val client = createHttpClient(engine = proxiedEngine(http("user1", "hunter2")))
            assertEquals("ok", client.get("http://target.example/x.m3u8").bodyAsText())
            client.close()
            assertNull(server.takeRequest().headers["Proxy-Authorization"])
            assertEquals("Basic dXNlcjE6aHVudGVyMg==", server.takeRequest().headers["Proxy-Authorization"])
        }

    @Test
    fun httpProxyGivesUpAfterSecond407() =
        runBlocking {
            repeat(3) { server.enqueue(challenge()) }
            val client = createHttpClient(engine = proxiedEngine(http("user1", "wrong")))
            val failure = assertFailsWith<LurkException> { client.get("http://target.example/x.m3u8") }
            client.close()
            assertEquals(LurkError.Http(407), failure.error)
            assertEquals(2, server.requestCount)
        }

    /** Answers every request with 407, except a CONNECT to a host in [open], whose tunnel closes at once. */
    private fun refuseAllBut(vararg open: String) {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val target = request.requestLine.substringAfter(' ').substringBefore(':')
                    if (target !in open) return challenge()
                    return MockResponse
                        .Builder()
                        .code(200)
                        .onResponseEnd(SocketEffect.CloseSocket())
                        .build()
                }
            }
    }

    private fun errorFrom(
        proxy: EngineProxy.Http,
        url: String,
        requestTimeoutMs: Long = 10_000,
    ): LurkException =
        runBlocking {
            val engine = proxiedEngine(proxy)
            val client = createHttpClient(engine = engine, requestTimeoutMs = requestTimeoutMs)
            try {
                assertFailsWith<LurkException> { client.get(url) }
            } finally {
                client.close()
                engine.close()
            }
        }

    @Test
    fun refusedLoginIs407ForHttpAndHttps() {
        refuseAllBut()
        val proxy = http("user1", "hunter2")
        listOf("http", "https").forEach { scheme ->
            val failure = errorFrom(proxy, "$scheme://target.example/x.m3u8")
            assertEquals(LurkError.Http(407), failure.error, scheme)
            val text = failure.stackTraceToString()
            listOf("user1", "hunter2", "dXNlcjE6aHVudGVyMg==", "127.0.0.1", ":${proxy.port}").forEach { secret ->
                assertFalse(secret in text, "$scheme failure shows the proxy or its login")
            }
        }
    }

    @Test
    fun missingLoginIs407ForHttpAndHttps() {
        refuseAllBut()
        val proxy = http()
        listOf("http", "https").forEach { scheme ->
            assertEquals(LurkError.Http(407), errorFrom(proxy, "$scheme://target.example/x.m3u8").error, scheme)
        }
    }

    @Test
    fun refusedLoginIsNotSentAgain() {
        refuseAllBut()
        errorFrom(http("user1", "wrong"), "https://target.example/x.m3u8")
        assertEquals(1, server.requestCount)
    }

    @Test
    fun proxyThatIsOffStaysOffline() {
        val proxy = http("user1", "hunter2")
        server.close()
        listOf("http", "https").forEach { scheme ->
            assertEquals(LurkError.Offline, errorFrom(proxy, "$scheme://target.example/x.m3u8").error, scheme)
        }
    }

    @Test
    fun slowProxyStaysTimeout() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    challenge().newBuilder().headersDelay(2, TimeUnit.SECONDS).build()
            }
        val proxy = http("user1", "hunter2")
        listOf("http", "https").forEach { scheme ->
            val failure = errorFrom(proxy, "$scheme://target.example/x.m3u8", requestTimeoutMs = 300)
            assertEquals(LurkError.Timeout, failure.error, scheme)
        }
    }

    @Test
    fun refusalOnlyMarksTheRequestThatWasRefused() =
        runBlocking {
            refuseAllBut("open.example")
            val engine = proxiedEngine(http("user1", "hunter2"))
            val client = createHttpClient(engine = engine)
            val hosts = List(12) { if (it % 2 == 0) "refused.example" else "open.example" }
            val errors =
                hosts
                    .map { host ->
                        async(Dispatchers.IO) {
                            assertFailsWith<LurkException> { client.get("https://$host/x.m3u8") }.error
                        }
                    }.awaitAll()
            client.close()
            engine.close()
            // An open tunnel closes before TLS, which is an ordinary connection failure.
            val expected = hosts.map { if (it == "open.example") LurkError.Offline else LurkError.Http(407) }
            assertEquals(expected, errors)
        }

    @Test
    fun engineToStringHidesSecrets() {
        val http = EngineProxy.Http("proxy.example", 8080, "user1", "hunter2")
        val text = http.toString()
        assertFalse("user1" in text)
        assertFalse("hunter2" in text)
        assertTrue("proxy.example" in text)
    }

    @Test
    fun httpProxyAuthEncodesNonAsciiCredentialsAsUtf8() =
        runBlocking {
            server.enqueue(challenge())
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(200)
                    .body("ok")
                    .build(),
            )
            val client = createHttpClient(engine = proxiedEngine(http("us\u00e9r", "p\u00e4ss")))
            client.get("http://target.example/x.m3u8")
            client.close()
            server.takeRequest()
            val expected =
                "Basic " +
                    java.util.Base64
                        .getEncoder()
                        .encodeToString("us\u00e9r:p\u00e4ss".toByteArray(Charsets.UTF_8))
            assertEquals(expected, server.takeRequest().headers["Proxy-Authorization"])
        }

    @Test
    fun closingTheEngineShutsDownTheOkHttpClient() {
        val okHttp = proxiedOkHttpClient(EngineProxy.Http("127.0.0.1", 1))
        shuttingDownEngine(
            io.ktor.client.engine.okhttp.OkHttp
                .create { preconfigured = okHttp },
            okHttp,
        ).close()
        assertTrue(okHttp.dispatcher.executorService.isShutdown)
    }
}
