package io.github.kemurixd.lurk.core.network

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.ChallengeHandler
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.credentialForTrust
import platform.Foundation.serverTrust
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val HOST = "target.example"
private const val USER = "user1"
private const val PASSWORD = "hunter2"
private const val REQUEST_TIMEOUT_MS = 10_000L

/** The proxy's login is for the proxy alone. A site reached through a tunnel must never be sent it. */
class AppleProxyLoginScopeTest {
    private val login = basic(USER, PASSWORD)

    /** The production handler, except that the test site's self-signed certificate is accepted. */
    @OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
    private fun trustingTestSite(production: ChallengeHandler): ChallengeHandler =
        { session, task, challenge, answer ->
            val space = challenge.protectionSpace
            if (space.authenticationMethod == NSURLAuthenticationMethodServerTrust && space.host == HOST) {
                answer(NSURLSessionAuthChallengeUseCredential, NSURLCredential.credentialForTrust(space.serverTrust))
            } else {
                production(session, task, challenge, answer)
            }
        }

    /** Put together like `proxiedEngine`, which offers no way to trust another certificate. */
    private fun clientVia(proxy: LocalProxy): HttpClient {
        val config = EngineProxy.Http("127.0.0.1", proxy.port, USER, PASSWORD)
        val proxyLogin = ProxyLogin(config)
        val engine =
            appleEngine(
                onChallenge = trustingTestSite(answerWith(proxyLogin)),
                configureRequest = { addLoginToPlainHttp(proxyLogin) },
                configureSession = {
                    connectionProxyDictionary = proxySettings(config)
                    URLCredentialStorage = null
                },
            )
        return createHttpClient(engine = engine, requestTimeoutMs = REQUEST_TIMEOUT_MS)
    }

    /** Runs [request] against an HTTPS site that gives [answer], through a proxy that wants the login. */
    private suspend fun <T> withSite(
        answer: String,
        request: suspend (HttpClient) -> T,
    ): T =
        TlsSite.use(answer) { site, port ->
            val proxy = LocalProxy.start(accepts = login, tunnelPort = port)
            val client = clientVia(proxy)
            val result =
                try {
                    request(client)
                } finally {
                    client.close()
                    proxy.close()
                }
            // Without a request that got through, there would be nothing to conclude.
            val heads = site.heads.value
            assertTrue(heads.isNotEmpty(), "the site was never reached, the request gave $result")
            listOf("Proxy-Authorization", login.removePrefix("Basic "), USER, PASSWORD).forEach { secret ->
                assertFalse(heads.any { it.contains(secret, ignoreCase = true) }, "the site was sent the proxy login")
            }
            result
        }

    @Test
    fun loginOpensTheTunnelAndStaysOutOfIt() =
        runBlocking {
            val answer = "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok"
            assertEquals("ok", withSite(answer) { it.get("https://$HOST/x.m3u8").bodyAsText() })
        }

    @Test
    fun siteThatAnswers407IsNotSentTheLogin() =
        runBlocking {
            val answer =
                "HTTP/1.1 407 Proxy Authentication Required\r\n" +
                    "Proxy-Authenticate: Basic realm=\"p\"\r\nContent-Length: 0\r\n\r\n"
            val error =
                withSite(answer) { client ->
                    assertFailsWith<LurkException> { client.get("https://$HOST/x.m3u8") }.error
                }
            assertNotEquals(LurkError.Timeout, error, "the request hung")
        }
}
