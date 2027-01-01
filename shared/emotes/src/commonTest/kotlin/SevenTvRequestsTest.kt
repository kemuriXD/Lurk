package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.config.RemoteConfig
import io.github.kemurixd.lurk.core.config.SevenTvConfig
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.createHttpClient
import io.github.kemurixd.lurk.core.testing.readModuleFile
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class SevenTvRequestsTest {
    private val asked = mutableListOf<Duration>()
    private val timeouts = mutableListOf<Long?>()
    private var running = 0

    /** The n-th request gets the n-th of [answers]: how long it takes, and its status. */
    private fun TestScope.api(
        vararg answers: Pair<Duration, HttpStatusCode>,
        sevenTv: SevenTvConfig = SevenTvConfig(),
    ): EmoteApi {
        val engine =
            MockEngine(
                MockEngineConfig().apply {
                    dispatcher = StandardTestDispatcher(testScheduler)
                    addHandler { request ->
                        val (time, status) = answers[asked.size]
                        asked += currentTime.milliseconds
                        val timeout = request.getCapabilityOrNull(HttpTimeoutCapability)
                        timeouts += listOf(timeout?.requestTimeoutMillis, timeout?.socketTimeoutMillis)
                        running++
                        try {
                            delay(time)
                        } finally {
                            running--
                        }
                        respond("""{"id":"s","emotes":[],"sets":{}}""", status)
                    }
                },
            )
        return EmoteApi(createHttpClient(engine), SevenTvHealth(remoteConfig(sevenTv)))
    }

    private fun remoteConfig(sevenTv: SevenTvConfig): MutableStateFlow<RemoteConfig> {
        val config =
            Json { ignoreUnknownKeys = true }
                .decodeFromString<RemoteConfig>(readModuleFile("../../config/remote.json"))
        return MutableStateFlow(config.copy(emotes = config.emotes.copy(sevenTv = sevenTv)))
    }

    private val ok = HttpStatusCode.OK
    private val gone = HttpStatusCode.GatewayTimeout

    @Test
    fun aSlowAnswerIsWaitedFor() =
        runTest {
            api(50.seconds to ok, 50.seconds to ok).sevenTvUser(Platform.TWITCH, "1")
            assertEquals(50.seconds, currentTime.milliseconds)
            assertEquals(List<Long?>(4) { 60_000 }, timeouts, "the engine has its own limit for silence")
        }

    @Test
    fun aQuickAnswerNeedsNoSecondRequest() =
        runTest {
            api(7.seconds to ok).sevenTvGlobal()
            assertEquals(listOf(0.seconds), asked)
        }

    @Test
    fun theFirstOfTwoAnswersIsTakenAndTheOtherLetGo() =
        runTest {
            api(40.seconds to ok, 2.seconds to ok).sevenTvGlobal()
            assertEquals(listOf(0.seconds, 8.seconds), asked)
            assertEquals(10.seconds, currentTime.milliseconds)
            runCurrent()
            assertEquals(0, running)
        }

    @Test
    fun oneFailedRequestLeavesTheOther() =
        runTest {
            api(20.seconds to gone, 20.seconds to ok).sevenTvGlobal()
            assertEquals(28.seconds, currentTime.milliseconds)
            assertEquals(2, asked.size)
        }

    @Test
    fun aQuickFailureIsNotAskedTwice() =
        runTest {
            val api = api(1.seconds to gone)
            assertEquals(LurkError.Http(504), assertFailsWith<LurkException> { api.sevenTvGlobal() }.error)
            assertEquals(1, asked.size)
        }

    @Test
    fun twoFailuresAreOne() =
        runTest {
            val api = api(20.seconds to gone, 20.seconds to gone)
            assertEquals(LurkError.Http(504), assertFailsWith<LurkException> { api.sevenTvGlobal() }.error)
            assertEquals(2, asked.size)
        }

    @Test
    fun theNumbersComeFromTheConfig() =
        runTest {
            val sevenTv = SevenTvConfig(timeoutMs = 20_000, hedgeAfterMs = 3_000)
            api(10.seconds to ok, 10.seconds to ok, sevenTv = sevenTv).sevenTvGlobal()
            assertEquals(listOf(0.seconds, 3.seconds), asked)
            assertEquals(20_000, timeouts.first())
        }

    @Test
    fun theOthersAreAskedOnce() =
        runTest {
            api(20.seconds to ok).ffzGlobal()
            assertEquals(1, asked.size)
            assertEquals(30_000, timeouts.first())
        }
}
