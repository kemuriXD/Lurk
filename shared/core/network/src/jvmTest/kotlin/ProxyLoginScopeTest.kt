package io.github.kemurixd.lurk.core.network

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Credentials
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val AUTH_HEADER = "Proxy-Authorization"

/** The proxy's login is for the proxy alone. A site reached through a tunnel must never be sent it. */
class ProxyLoginScopeTest {
    private val login = Credentials.basic("user1", "hunter2")
    private val site = MockWebServer()
    private lateinit var proxy: TunnelProxy

    @BeforeTest
    fun setUp() {
        site.useHttps(tls.context.socketFactory)
        site.start()
        proxy = TunnelProxy(login, site.port)
    }

    @AfterTest
    fun tearDown() {
        proxy.close()
        site.close()
    }

    private fun answer(
        code: Int,
        body: String = "",
    ) = MockResponse.Builder().code(code).body(body)

    /** Runs [block] on a client that uses the real proxy setup and also trusts the test site. */
    private fun <T> withClient(block: suspend (HttpClient) -> T): T =
        runBlocking {
            val okHttp =
                proxiedOkHttpClient(EngineProxy.Http("127.0.0.1", proxy.port, "user1", "hunter2"))
                    .newBuilder()
                    .sslSocketFactory(tls.context.socketFactory, tls.trustManager)
                    .build()
            val engine = shuttingDownEngine(OkHttp.create { preconfigured = okHttp }, okHttp)
            val client = createHttpClient(engine = engine)
            try {
                block(client)
            } finally {
                client.close()
                engine.close()
            }
        }

    /** The login in each request the site has received. */
    private fun loginsSeenBySite() = List(site.requestCount) { site.takeRequest().headers[AUTH_HEADER] }

    @Test
    fun siteThatAnswers407IsNotSentTheLogin() {
        repeat(3) { site.enqueue(answer(407).addHeader("Proxy-Authenticate", "Basic realm=\"p\"").build()) }
        val failure =
            withClient { client ->
                assertFailsWith<LurkException> { client.get("https://target.example/x.m3u8") }
            }
        assertEquals(listOf<String?>(null), loginsSeenBySite())
        assertEquals(LurkError.Http(407), failure.error)
    }

    @Test
    fun loginGoesOnTheConnectOnly() {
        site.enqueue(answer(200, "ok").build())
        assertEquals("ok", withClient { it.get("https://target.example/x.m3u8").bodyAsText() })
        assertEquals(listOf<Pair<String, String?>>("CONNECT target.example:443 HTTP/1.1" to login), proxy.requests)
        assertEquals(listOf<String?>(null), loginsSeenBySite())
    }

    @Test
    fun redirectToHttpsLeavesTheLoginBehind() {
        site.enqueue(answer(200, "ok").build())
        assertEquals("ok", withClient { it.get("http://target.example/x.m3u8").bodyAsText() })
        val expected =
            listOf(
                "GET http://target.example/x.m3u8 HTTP/1.1" to null,
                "GET http://target.example/x.m3u8 HTTP/1.1" to login,
                "CONNECT target.example:443 HTTP/1.1" to login,
            )
        assertEquals(expected, proxy.requests)
        assertEquals(listOf<String?>(null), loginsSeenBySite())
    }

    private companion object {
        val tls by lazy { TestTls() }
    }
}
