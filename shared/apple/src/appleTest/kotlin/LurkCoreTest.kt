package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.createHttpClient
import io.github.kemurixd.lurk.core.storage.SecureStore
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.playback.ResolvedStream
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private const val BLOCK_PAGE =
    """<!DOCTYPE html><html><head><title>Just a moment...</title></head>""" +
        """<body><script src="/cdn-cgi/challenge-platform/h/b/orchestrate/chl_page/v1"></script></body></html>"""

private const val MASTER_URL = "https://playback.example/master.m3u8"

private const val MASTER = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000000\nhttps://playback.example/video.m3u8\n"

private const val LIVE_CHANNEL =
    """{"id":1000001,"slug":"somechannel","playback_url":"$MASTER_URL","livestream":{"is_live":true}}"""

private const val PLAYBACK_TOKEN =
    """{"data":{"streamPlaybackAccessToken":{"value":"{}","signature":"signature1"}}}"""

private const val TWITCH_MASTER_PATH = "/api/channel/hls/somechannel.m3u8"

private const val ONE_SECOND_MS = 1_000L

/** A limit on real time, far above what ending a job takes. */
private val REAL_WAIT = 10.seconds

private typealias Reply = suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData

@OptIn(ExperimentalCoroutinesApi::class)
class LurkCoreTest {
    private class MemoryStore : SecureStore {
        private val values = mutableMapOf<String, String>()

        override suspend fun get(key: String): String? = values[key]

        override suspend fun put(
            key: String,
            value: String,
        ) {
            values[key] = value
        }

        override suspend fun remove(key: String) {
            values.remove(key)
        }

        override suspend fun clear() = values.clear()
    }

    private class OneDispatcher(
        private val dispatcher: CoroutineDispatcher,
    ) : DispatcherProvider {
        override val io get() = dispatcher
        override val default get() = dispatcher
        override val main get() = dispatcher
    }

    private var requests = 0

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** The real core, with the network answered by [reply] and everything on the test's clock. */
    private fun TestScope.core(reply: Reply): LurkCore {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val engine =
            MockEngine(
                MockEngineConfig().apply {
                    this.dispatcher = dispatcher
                    addHandler { request ->
                        requests++
                        reply(request)
                    }
                },
            )
        return LurkCore(
            MemoryStore(),
            module {
                single<DispatcherProvider> { OneDispatcher(dispatcher) }
                single<HttpClient> { createHttpClient(engine, get()) }
            },
        )
    }

    @Test
    fun closeStopsRunningWork() =
        runTest {
            val core = core { awaitCancellation() }
            val state = core.topLive().state
            val seen = mutableListOf<TopLiveUiState>()
            val collector = backgroundScope.launch { state.collect { seen += it } }
            runCurrent()
            assertTrue(collector.isActive)
            assertTrue(seen.isNotEmpty())
            assertTrue(requests > 0, "the first pages should be loading")

            core.close()
            // The saved settings are read on a real thread, so a job caught at that may take a moment to end.
            withContext(Dispatchers.Default) { withTimeoutOrNull(REAL_WAIT) { core.jobs.joinAll() } }
            runCurrent()

            assertTrue(core.jobs.all { it.isCompleted }, "still running: ${core.jobs.filterNot { it.isCompleted }}")
            assertTrue(collector.isCompleted, "the collector should have ended")
        }

    @Test
    fun closeEndsAnOpenStream() =
        runTest {
            val core =
                core { request ->
                    if (request.url.toString() == MASTER_URL) {
                        respond(MASTER)
                    } else {
                        respond(LIVE_CHANNEL, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                    }
                }
            val scope = core.scope.coroutineContext.job
            val before = scope.children.toSet()

            assertIs<Outcome.Success<ResolvedStream>>(core.resolve(ChannelRef(Platform.KICK, "somechannel")))
            val session = (scope.children.toSet() - before).single()
            assertTrue(session.isActive)

            core.close()
            core.close()
            runCurrent()

            assertTrue(session.isCompleted, "the session should have ended")
            assertFalse(scope.isActive)
        }

    @Test
    fun resolveAsksForH264OnlyByDefault() =
        runTest {
            var master: Url? = null
            val core =
                core { request ->
                    if (request.url.encodedPath == TWITCH_MASTER_PATH) {
                        master = request.url
                        respond(MASTER)
                    } else {
                        respond(PLAYBACK_TOKEN, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                    }
                }

            assertIs<Outcome.Success<ResolvedStream>>(core.resolve(ChannelRef(Platform.TWITCH, "somechannel")))

            assertEquals("h264", master?.parameters?.get("supported_codecs"))
            core.close()
        }

    @Test
    fun blockedWithoutAWebViewFailsAtOnce() =
        runTest {
            val core =
                core {
                    respond(BLOCK_PAGE, HttpStatusCode.Forbidden, headersOf(HttpHeaders.ContentType, "text/html"))
                }

            val result = core.resolve(ChannelRef(Platform.KICK, "somechannel"))

            assertEquals(Outcome.Failure(LurkError.Blocked), result)
            assertTrue(currentTime < ONE_SECOND_MS, "took $currentTime ms")
            assertEquals(1, requests)
            core.close()
        }

    @Test
    fun topLiveIsTheSameUntilClosed() =
        runTest {
            val core = core { awaitCancellation() }

            assertSame(core.topLive(), core.topLive())
            core.close()
        }

    @Test
    fun aNewCoreWorksAfterTheOldOneClosed() =
        runTest {
            core { awaitCancellation() }.close()
            val core = core { respond("", HttpStatusCode.NotFound) }

            assertEquals(
                Outcome.Failure(LurkError.NotFound),
                core.resolve(ChannelRef(Platform.KICK, "somechannel")),
            )
            core.close()
        }
}
