package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.network.createHttpClient
import io.github.kemurixd.lurk.core.storage.SettingsStore
import io.github.kemurixd.lurk.feature.testing.InMemorySecureStore
import io.github.kemurixd.lurk.feature.testing.TestDispatchers
import io.github.kemurixd.lurk.feature.testing.inMemorySettingsStore
import io.github.kemurixd.lurk.playback.PlaybackPrefs
import io.github.kemurixd.lurk.playback.PlaylistResolver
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
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.setMain
import org.koin.dsl.module
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

internal const val KICK_MASTER_URL = "https://playback.example/v1/master.m3u8?token=secret"
internal const val KICK_MEDIA_URL = "https://playback.example/v1/video.m3u8"

private const val KICK_MASTER = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000000,RESOLUTION=1280x720\nvideo.m3u8\n"

private const val KICK_MEDIA =
    "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:2.000,live\nhttps://pieces.example/1.ts\n" +
        "#EXTINF:2.000,live\nhttps://pieces.example/2.ts\n#EXT-X-PREFETCH:https://pieces.example/3.ts\n"

private const val LIVE_CHANNEL =
    """{"id":1000001,"slug":"somechannel","playback_url":"$KICK_MASTER_URL","livestream":{"is_live":true}}"""

internal typealias Reply = suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData

/** Kick with one live channel and its playlists. */
internal val kickIsLive: Reply = { request ->
    when (request.url.toString()) {
        KICK_MASTER_URL -> respond(KICK_MASTER)
        KICK_MEDIA_URL -> respond(KICK_MEDIA)
        else -> respondJson(LIVE_CHANNEL)
    }
}

internal fun MockRequestHandleScope.respondJson(text: String): HttpResponseData =
    respond(text, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

internal class FakePathMonitor : PathMonitor {
    var answer: (online: Boolean, expensive: Boolean) -> Unit = { _, _ -> }
    var cancels = 0

    override fun start(onPath: (online: Boolean, expensive: Boolean) -> Unit) {
        answer = onPath
    }

    override fun cancel() {
        cancels++
    }
}

/**
 * The real core, with the network answered by [reply] and everything on the test's clock. The settings are kept in
 * memory, or in the real store with [realSettings], which works on a thread of its own. It is closed with the test at
 * the latest: one left open would lend its services to the next.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.testCore(
    tv: Boolean = false,
    monitor: PathMonitor = FakePathMonitor(),
    realSettings: Boolean = false,
    reply: Reply,
): LurkCore {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    val engine =
        MockEngine(
            MockEngineConfig().apply {
                this.dispatcher = dispatcher
                addHandler(reply)
            },
        )
    return LurkCore(
        tv,
        InMemorySecureStore(),
        module {
            single<DispatcherProvider> { TestDispatchers(dispatcher) }
            single<HttpClient> { createHttpClient(engine, get()) }
            single<PathMonitor> { monitor }
            if (!realSettings) single<SettingsStore> { inMemorySettingsStore() }
        },
    ).also { core -> backgroundScope.coroutineContext.job.invokeOnCompletion { core.close() } }
}

/** The media playlist of [kickIsLive] with three dated pieces of 2 s, the newest of which ends at [end]. */
internal fun MockRequestHandleScope.respondPieces(end: Instant): HttpResponseData =
    respond(
        (2 downTo 0).joinToString("", "#EXTM3U\n#EXT-X-TARGETDURATION:6\n") {
            val start = end - 2.seconds * (it + 1)
            "#EXT-X-PROGRAM-DATE-TIME:$start\n#EXTINF:2.000,live\nhttps://pieces.example/$it.ts\n"
        },
    )

/** What the shared controller would hand its engine for [channel]. */
internal suspend fun LurkCore.resolved(channel: ChannelRef): ResolvedStream =
    assertIs<Outcome.Success<ResolvedStream>>(
        koin.get<PlaylistResolver>().resolve(channel, PlaybackPrefs(), scope),
    ).value

/** Writes down what it is told, and reports nothing by itself. */
internal class FakeApplePlayer : ApplePlayer {
    data class Loaded(
        val id: Int,
        val address: String,
        val play: Boolean,
        val behindLive: Double?,
    )

    val loads = mutableListOf<Loaded>()

    /** Every call in order, a load as `load`. */
    val calls = mutableListOf<String>()

    /** Runs inside each call, as a player that reports at once does. */
    var onCall: (String) -> Unit = {}

    override fun load(
        id: Int,
        address: String,
        play: Boolean,
        behindLive: Double?,
    ) {
        loads += Loaded(id, address, play, behindLive)
        called("load")
    }

    override fun play() = called("play")

    override fun pause() = called("pause")

    override fun seekBehindLive(seconds: Double) = called("seekBehindLive $seconds")

    override fun seekToLive() = called("seekToLive")

    override fun setBehindLive(seconds: Double?) = called("setBehindLive $seconds")

    override fun unload() = called("unload")

    private fun called(name: String) {
        calls += name
        onCall(name)
    }
}
